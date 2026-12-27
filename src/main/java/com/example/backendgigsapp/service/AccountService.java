package com.example.backendgigsapp.service;

import com.example.backendgigsapp.config.AccountProperties;
import com.example.backendgigsapp.dto.AccountResponse;
import com.example.backendgigsapp.dto.ProfileSettings;
import com.example.backendgigsapp.email.AccountEmails;
import com.example.backendgigsapp.email.EmailLimiter;
import com.example.backendgigsapp.email.EmailMessage;
import com.example.backendgigsapp.email.EmailSender;
import com.example.backendgigsapp.entity.UsersEntity;
import com.example.backendgigsapp.exception.ApiException;
import com.example.backendgigsapp.repository.PopularityRepository;
import com.example.backendgigsapp.repository.UserRepository;
import com.example.backendgigsapp.security.LoginRules;
import com.example.backendgigsapp.security.PasswordVerifier;
import com.example.backendgigsapp.security.PasswordVerifier.Source;
import com.example.backendgigsapp.service.AccountTokenService.Owner;
import com.example.backendgigsapp.service.AccountTokenService.Purpose;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Email address, forgotten password and deletion of an account.
 * Emails are sent once the transaction is over: a slow provider must not hold a database connection,
 * and a failed transaction must not send anything.
 */
@Service
public class AccountService {

    private static final Logger logger = LoggerFactory.getLogger(AccountService.class);

    private final UserRepository userRepository;
    private final PopularityRepository popularityRepository;
    private final UserPreferencesService preferencesService;
    private final UserCacheService userCacheService;
    private final AccountTokenService tokenService;
    private final AccountEmails emails;
    private final EmailSender emailSender;
    private final EmailLimiter emailLimiter;
    private final PasswordEncoder passwordEncoder;
    private final PasswordVerifier passwordVerifier;
    private final JdbcClient jdbcClient;
    private final TransactionTemplate transaction;
    private final AccountProperties properties;

    public AccountService(UserRepository userRepository, PopularityRepository popularityRepository,
                          UserPreferencesService preferencesService,
                          UserCacheService userCacheService, AccountTokenService tokenService,
                          AccountEmails emails, EmailSender emailSender, EmailLimiter emailLimiter,
                          PasswordEncoder passwordEncoder, PasswordVerifier passwordVerifier, JdbcClient jdbcClient,
                          TransactionTemplate transaction, AccountProperties properties) {
        this.userRepository = userRepository;
        this.popularityRepository = popularityRepository;
        this.preferencesService = preferencesService;
        this.userCacheService = userCacheService;
        this.tokenService = tokenService;
        this.emails = emails;
        this.emailSender = emailSender;
        this.emailLimiter = emailLimiter;
        this.passwordEncoder = passwordEncoder;
        this.passwordVerifier = passwordVerifier;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.properties = properties;
    }

    public AccountResponse getAccount(UUID userId) {
        return toResponse(requireUser(userId));
    }

    /** Registration succeeds even if the email cannot be sent: it can be asked again from the account. */
    public void sendConfirmationAfterRegistration(UsersEntity user) {
        if (user.getPendingEmail() != null && emailLimiter.tryAcquire(user.getPendingEmail())) {
            sendQuietly(confirmationOf(user));
        }
    }

    /** The former login becomes free, and the former address of the profile stops working. */
    public AccountResponse changeLogin(UUID userId, String login, String password) {
        LoginRules.requireShareable(login);
        UsersEntity user = requireUser(userId);
        requirePassword(user, password);
        user.setLogin(login);
        try {
            return toResponse(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            throw UserService.loginInUse();
        }
    }

    public AccountResponse updateProfile(UUID userId, ProfileSettings settings) {
        UsersEntity user = requireUser(userId);
        if (settings.isPublic()) {
            LoginRules.requireShareable(user.getLogin());
        }
        user.setProfilePublic(settings.isPublic());
        user.setProfileShowReviews(settings.showReviews());
        user.setProfileShowUpcoming(settings.showUpcoming());
        return toResponse(userRepository.saveAndFlush(user));
    }

    /** The current address stays in use until the new one is confirmed. */
    public AccountResponse changeEmail(UUID userId, String email, String password) {
        UsersEntity user = requireUser(userId);
        requirePassword(user, password);
        if (email.equalsIgnoreCase(user.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_UNCHANGED", "This address is already confirmed.");
        }
        acquireEmail(email);
        user.setPendingEmail(email);
        jdbcClient.sql("update users set pending_email = :email where id = :userId")
                .param("email", email).param("userId", userId).update();
        send(confirmationOf(user));
        return toResponse(user);
    }

    public void resendConfirmation(UUID userId) {
        UsersEntity user = requireUser(userId);
        if (user.getPendingEmail() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "NOTHING_TO_CONFIRM", "There is no address to confirm.");
        }
        acquireEmail(user.getPendingEmail());
        send(confirmationOf(user));
    }

    public void confirmEmail(String token) {
        EmailMessage notice;
        try {
            notice = transaction.execute(status -> {
                Owner owner = consume(token, Purpose.CONFIRM_EMAIL);
                UsersEntity user = userRepository.findById(owner.userId())
                        .filter(found -> owner.email().equals(found.getPendingEmail()))
                        .orElseThrow(AccountService::invalidLink);
                String formerEmail = user.getEmail();
                user.setEmail(user.getPendingEmail());
                user.setPendingEmail(null);
                userRepository.saveAndFlush(user);
                // A reset link sent to the former address must not work anymore.
                tokenService.deleteAll(user.getId());
                return formerEmail == null ? null
                        : emails.emailChanged(formerEmail, user.getLogin(), languageOf(user.getId()));
            });
        } catch (DataIntegrityViolationException exception) {
            // Only the owner of the mailbox can get here, so this does not reveal who has an account.
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Another account already uses this address.");
        }
        sendQuietly(notice);
    }

    /** Never says whether the address is known, neither in the answer nor through its duration. */
    public void forgotPassword(String email) {
        long start = System.nanoTime();
        userRepository.findByEmail(email)
                .filter(user -> emailLimiter.tryAcquire(user.getEmail()))
                .ifPresent(user -> sendQuietly(emails.resetPassword(user.getEmail(), user.getLogin(),
                        languageOf(user.getId()),
                        tokenService.create(user.getId(), user.getEmail(), Purpose.RESET_PASSWORD,
                                properties.resetLifetime()))));
        waitUntil(start, properties.forgotPasswordDuration());
    }

    public void resetPassword(String token, String password) {
        EmailMessage notice = transaction.execute(status -> {
            Owner owner = consume(token, Purpose.RESET_PASSWORD);
            UsersEntity user = userRepository.findById(owner.userId())
                    .filter(found -> owner.email().equals(found.getEmail()))
                    .orElseThrow(AccountService::invalidLink);
            user.setPasswordHash(passwordEncoder.encode(password));
            user.setSessionVersion(user.getSessionVersion() + 1);
            userRepository.saveAndFlush(user);
            tokenService.deleteAll(user.getId());
            // The owner of the mailbox must not stay blocked by someone else's attempts.
            passwordVerifier.reset(Source.stranger(user.getLogin()));
            return emails.passwordChanged(user.getEmail(), user.getLogin(), languageOf(user.getId()));
        });
        sendQuietly(notice);
    }

    /** Deletes the user with everything that belongs to them, and the artists and venues nobody else uses. */
    public void deleteAccount(UUID userId, String password) {
        UsersEntity user = requireUser(userId);
        requirePassword(user, password);
        EmailMessage notice = user.getEmail() == null ? null
                : emails.accountDeleted(user.getEmail(), user.getLogin(), languageOf(userId));

        transaction.executeWithoutResult(status -> {
            List<UUID> artistIds = jdbcClient.sql("""
                            select distinct ga.artist_id from gig_artists ga join gigs g on g.id = ga.gig_id
                            where g.user_id = :userId
                            """)
                    .param("userId", userId).query(UUID.class).list();
            List<UUID> venueIds = jdbcClient.sql("select distinct venue_id from gigs where user_id = :userId")
                    .param("userId", userId).query(UUID.class).list();

            // Gigs, preferences and tokens follow through "on delete cascade".
            jdbcClient.sql("delete from users where id = :userId").param("userId", userId).update();

            if (!artistIds.isEmpty()) {
                jdbcClient.sql("""
                                delete from artists a where a.id in (:ids)
                                and not exists (select 1 from gig_artists ga where ga.artist_id = a.id)
                                """)
                        .param("ids", artistIds).update();
            }
            if (!venueIds.isEmpty()) {
                jdbcClient.sql("""
                                delete from venues v where v.id in (:ids)
                                and not exists (select 1 from gigs g where g.venue_id = v.id)
                                """)
                        .param("ids", venueIds).update();
            }
            popularityRepository.refresh(artistIds, venueIds);
        });
        userCacheService.evictUser(userId);
        sendQuietly(notice);
    }

    private EmailMessage confirmationOf(UsersEntity user) {
        String token = tokenService.create(user.getId(), user.getPendingEmail(),
                Purpose.CONFIRM_EMAIL, properties.confirmationLifetime());
        return emails.confirmEmail(user.getPendingEmail(), languageOf(user.getId()), token);
    }

    private Owner consume(String token, Purpose purpose) {
        return tokenService.consume(token, purpose).orElseThrow(AccountService::invalidLink);
    }

    private static ApiException invalidLink() {
        return new ApiException(HttpStatus.GONE, "INVALID_LINK", "This link is no longer valid.");
    }

    private UsersEntity requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
    }

    private void requirePassword(UsersEntity user, String password) {
        if (!passwordVerifier.matches(Source.session(user.getId()), password, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "WRONG_PASSWORD", "Wrong password.");
        }
    }

    private void acquireEmail(String address) {
        if (!emailLimiter.tryAcquire(address)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_EMAILS",
                    "Too many emails were sent to this address. Try again in an hour.");
        }
    }

    private void send(EmailMessage message) {
        try {
            emailSender.send(message);
        } catch (MailException exception) {
            logFailure(message, exception);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_NOT_SENT", "The email could not be sent.");
        }
    }

    private void sendQuietly(EmailMessage message) {
        if (message == null) {
            return;
        }
        try {
            emailSender.send(message);
        } catch (MailException exception) {
            logFailure(message, exception);
        }
    }

    // Neither the address nor the link goes to the logs; provider messages can repeat the address.
    private void logFailure(EmailMessage message, MailException exception) {
        logger.error("Email not sent: \"{}\" ({})", message.subject(), exception.getClass().getSimpleName());
    }

    private String languageOf(UUID userId) {
        return preferencesService.getForUser(userId).getLanguage();
    }

    private static AccountResponse toResponse(UsersEntity user) {
        return new AccountResponse(user.getLogin(), LoginRules.isShareable(user.getLogin()),
                user.getEmail(), user.getPendingEmail(),
                new ProfileSettings(user.isProfilePublic(), user.isProfileShowReviews(), user.isProfileShowUpcoming()));
    }

    private static void waitUntil(long start, Duration duration) {
        long remaining = duration.toNanos() - (System.nanoTime() - start);
        if (remaining <= 0) {
            return;
        }
        try {
            Thread.sleep(Duration.ofNanos(remaining));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
