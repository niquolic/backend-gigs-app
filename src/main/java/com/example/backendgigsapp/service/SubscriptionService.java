package com.example.backendgigsapp.service;

import com.example.backendgigsapp.billing.Plan;
import com.example.backendgigsapp.billing.StripeGateway;
import com.example.backendgigsapp.billing.StripeGateway.UnknownCustomerException;
import com.example.backendgigsapp.billing.SubscriptionState;
import com.example.backendgigsapp.config.BillingProperties;
import com.example.backendgigsapp.dto.SubscriptionResponse;
import com.example.backendgigsapp.dto.WithdrawalResponse;
import com.example.backendgigsapp.email.EmailLimiter;
import com.example.backendgigsapp.email.EmailMessage;
import com.example.backendgigsapp.email.EmailSender;
import com.example.backendgigsapp.email.SubscriptionEmails;
import com.example.backendgigsapp.entity.UsersEntity;
import com.example.backendgigsapp.exception.ApiException;
import com.example.backendgigsapp.repository.SubscriptionRepository;
import com.example.backendgigsapp.repository.UserRepository;
import com.stripe.model.Subscription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Subscription of a user. Stripe is the reference: at each change, its answer replaces our copy, which only serves
 * to know who has access without asking. No database connection is held during a call to Stripe.
 */
@Service
public class SubscriptionService {

    private static final Logger logger = LoggerFactory.getLogger(SubscriptionService.class);

    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final UserPreferencesService preferencesService;
    private final StripeGateway stripe;
    private final BillingProperties properties;
    private final SubscriptionEmails emails;
    private final EmailSender emailSender;
    private final EmailLimiter emailLimiter;

    public SubscriptionService(SubscriptionRepository subscriptionRepository, UserRepository userRepository,
                               UserPreferencesService preferencesService, StripeGateway stripe,
                               BillingProperties properties, SubscriptionEmails emails, EmailSender emailSender,
                               EmailLimiter emailLimiter) {
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.preferencesService = preferencesService;
        this.stripe = stripe;
        this.properties = properties;
        this.emails = emails;
        this.emailSender = emailSender;
        this.emailLimiter = emailLimiter;
    }

    public SubscriptionResponse get(UUID userId) {
        SubscriptionState state = subscriptionRepository.find(userId);
        Instant now = Instant.now();
        return new SubscriptionResponse(properties.isEnabled(), state.givesAccess(now),
                Arrays.stream(Plan.values()).map(plan -> new SubscriptionResponse.Offer(plan, plan.amount())).toList(),
                Plan.CURRENCIES,
                state.isOpen() ? new SubscriptionResponse.Current(state.plan(), state.amount(), state.currency(),
                        state.status(), state.currentPeriodEnd(), state.endsAt(), state.canBeWithdrawn(now)) : null);
    }

    /** Protects what the subscription opens. */
    public void requirePremium(UUID userId) {
        requireBillingEnabled();
        if (!subscriptionRepository.hasAccess(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SUBSCRIPTION_REQUIRED", "This needs a subscription.");
        }
    }

    /** Asks Stripe again: when the user comes back from its pages, its message may not have arrived yet. */
    public SubscriptionResponse refresh(UUID userId) {
        requireBillingEnabled();
        subscriptionRepository.findCustomer(userId).ifPresent(this::copyFromStripe);
        return get(userId);
    }

    /** Returns the address of the payment page. */
    public String startCheckout(UUID userId, Plan plan, String currency) {
        requireBillingEnabled();
        Optional<String> known = subscriptionRepository.findCustomer(userId);
        if (known.isPresent()) {
            try {
                return checkout(userId, known.get(), plan, currency);
            } catch (UnknownCustomerException exception) {
                subscriptionRepository.forgetCustomer(userId, known.get());
            }
        }
        return checkout(userId, createCustomer(userId), plan, currency);
    }

    /** Returns the address of the page to manage the subscription. */
    public String openPortal(UUID userId) {
        requireBillingEnabled();
        String customerId = requireCustomer(userId);
        try {
            return stripe.createPortal(customerId, languageOf(userId));
        } catch (UnknownCustomerException exception) {
            throw noSubscription();
        }
    }

    /** Stops the renewal: the access stays until the end of what is paid. */
    public SubscriptionResponse cancel(UUID userId) {
        requireBillingEnabled();
        SubscriptionState state = change(userId, stripe::cancelAtPeriodEnd);
        notifyCustomer(userId, email -> emails.cancelled(email, languageOf(userId), state));
        return get(userId);
    }

    /** Takes a cancellation back while the subscription is still there. */
    public SubscriptionResponse resume(UUID userId) {
        requireBillingEnabled();
        change(userId, stripe::resume);
        return get(userId);
    }

    /** Ends the subscription at once and gives the money back: the right to change one's mind after a purchase. */
    public WithdrawalResponse withdraw(UUID userId, String name, String email) {
        requireBillingEnabled();
        Instant declaredAt = Instant.now();
        String customerId = requireCustomer(userId);
        Subscription subscription = requireOpen(customerId);
        SubscriptionState state = StripeGateway.toState(subscription);
        if (!state.canBeWithdrawn(declaredAt)) {
            throw new ApiException(HttpStatus.CONFLICT, "WITHDRAWAL_CLOSED", "The time to withdraw is over.");
        }
        long refunded = stripe.withdraw(subscription, name, declaredAt);
        copyFromStripe(customerId);
        boolean sent = emailSender.trySend(
                emails.withdrawn(email, languageOf(userId), name, state, refunded, declaredAt));
        return new WithdrawalResponse(declaredAt, refunded, state.currency(), email, sent);
    }

    /** The message only says who changed. It is refused when Stripe cannot answer: it will be sent again. */
    public void receive(String payload, String signature) {
        if (!properties.isEnabled()) {
            return;
        }
        stripe.readNotice(payload, signature).ifPresent(notice ->
                // Unknown after the deletion of an account.
                subscriptionRepository.findUser(notice.customerId()).ifPresent(userId -> {
                    SubscriptionState state = copyFromStripe(notice.customerId());
                    if (notice.renewsSoon()) {
                        remindRenewal(userId, notice.customerId(), state);
                    }
                }));
    }

    /**
     * The law asks to warn before a year renews, one to three months ahead: Stripe is set to send its message 45 days
     * before (docs/stripe.md). A failure refuses the message, so that Stripe sends it again.
     */
    private void remindRenewal(UUID userId, String customerId, SubscriptionState state) {
        if (state.plan() != Plan.YEARLY || !state.isOpen() || state.endsAt() != null
                || subscriptionRepository.isReminded(customerId, state.currentPeriodEnd())) {
            return;
        }
        String email = stripe.findEmail(customerId).orElse(null);
        if (email == null || !emailSender.trySend(emails.renewsSoon(email, languageOf(userId), state))) {
            logger.error("The reminder before a yearly renewal could not be sent.");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_NOT_SENT", "The email could not be sent.");
        }
        subscriptionRepository.markReminded(customerId, state.currentPeriodEnd());
    }

    public void endForDeletedAccount(UUID userId) {
        if (properties.isEnabled()) {
            subscriptionRepository.findCustomer(userId).ifPresent(stripe::deleteCustomer);
        }
    }

    private String checkout(UUID userId, String customerId, Plan plan, String currency) {
        if (copyFromStripe(customerId).isOpen()) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_SUBSCRIBED", "There is already a subscription.");
        }
        return stripe.createCheckout(customerId, userId, plan, currency, languageOf(userId));
    }

    private String createCustomer(UUID userId) {
        UsersEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        return subscriptionRepository.saveCustomer(userId,
                stripe.createCustomer(userId, user.getLogin(), user.getEmail(), languageOf(userId)));
    }

    private SubscriptionState copyFromStripe(String customerId) {
        Instant askedAt = Instant.now();
        Optional<Subscription> subscription = stripe.findSubscription(customerId);
        SubscriptionState state = subscription.map(StripeGateway::toState).orElse(SubscriptionState.NONE);
        subscriptionRepository.save(customerId, state, askedAt);
        if (state.givesAccess(askedAt) && subscriptionRepository.markConfirmed(customerId, subscription.get().getId())) {
            subscriptionRepository.findUser(customerId).ifPresent(userId ->
                    notifyCustomer(userId, email -> emails.subscribed(email, languageOf(userId), state)));
        }
        return state;
    }

    private SubscriptionState change(UUID userId, Consumer<Subscription> action) {
        String customerId = requireCustomer(userId);
        action.accept(requireOpen(customerId));
        return copyFromStripe(customerId);
    }

    private String requireCustomer(UUID userId) {
        return subscriptionRepository.findCustomer(userId).orElseThrow(SubscriptionService::noSubscription);
    }

    /** Asked to Stripe rather than read in our copy, which can be late. */
    private Subscription requireOpen(String customerId) {
        try {
            return stripe.findSubscription(customerId)
                    .filter(subscription -> StripeGateway.toState(subscription).isOpen())
                    .orElseThrow(SubscriptionService::noSubscription);
        } catch (UnknownCustomerException exception) {
            throw noSubscription();
        }
    }

    /** What was done stays done when the email cannot be written or sent. */
    private void notifyCustomer(UUID userId, Function<String, EmailMessage> message) {
        try {
            subscriptionRepository.findCustomer(userId).flatMap(stripe::findEmail).filter(emailLimiter::tryAcquire)
                    .map(message).ifPresent(emailSender::trySend);
        } catch (ApiException | UnknownCustomerException exception) {
            logger.error("Subscription email not sent: the address could not be read in Stripe.");
        }
    }

    private String languageOf(UUID userId) {
        return preferencesService.getForUser(userId).getLanguage();
    }

    private void requireBillingEnabled() {
        if (!properties.isEnabled()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FEATURE_UNAVAILABLE", "This feature is temporarily unavailable.");
        }
    }

    private static ApiException noSubscription() {
        return new ApiException(HttpStatus.CONFLICT, "NO_SUBSCRIPTION", "There is no subscription to manage.");
    }
}
