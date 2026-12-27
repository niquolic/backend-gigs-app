package com.example.backendgigsapp.service;

import com.example.backendgigsapp.entity.UsersEntity;
import com.example.backendgigsapp.exception.ApiException;
import com.example.backendgigsapp.repository.UserRepository;
import com.example.backendgigsapp.request.UserRequest;
import com.example.backendgigsapp.security.DeviceTokenService;
import com.example.backendgigsapp.security.JwtService;
import com.example.backendgigsapp.security.LoginRules;
import com.example.backendgigsapp.security.PasswordVerifier;
import com.example.backendgigsapp.security.PasswordVerifier.Source;
import com.example.backendgigsapp.security.SessionService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;
import java.util.Optional;

@Service
public class UserService {

    private final UserRepository userRepo;
    private final UserPreferencesService userPreferencesService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SessionService sessionService;
    private final PasswordVerifier passwordVerifier;
    private final DeviceTokenService deviceTokenService;

    public UserService(UserRepository userRepo, UserPreferencesService userPreferencesService,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       SessionService sessionService, PasswordVerifier passwordVerifier,
                       DeviceTokenService deviceTokenService) {
        this.userRepo = userRepo;
        this.userPreferencesService = userPreferencesService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.sessionService = sessionService;
        this.passwordVerifier = passwordVerifier;
        this.deviceTokenService = deviceTokenService;
    }

    /** The device token is null when this browser already had a valid one. */
    public record Session(String token, String newDeviceToken) {
    }

    public Session login(UserRequest request, String deviceToken) {
        String login = request.login().trim();
        UsersEntity user = userRepo.findByLogin(login).orElse(null);
        String passwordHash = user == null ? null : user.getPasswordHash();
        Optional<String> device = deviceTokenService.findDevice(deviceToken, user);
        Source source = device.map(Source::device).orElseGet(() -> Source.stranger(login));
        if (!passwordVerifier.matches(source, request.password(), passwordHash)) {
            throw new NoSuchElementException("Invalid credentials.");
        }
        return new Session(jwtService.generateToken(user.getLogin(), user.getId(), user.getSessionVersion()),
                device.isPresent() ? null : deviceTokenService.create(user));
    }

    public void logout(String token) {
        sessionService.close(token);
    }

    /** Returns the new user, whose address still has to be confirmed. */
    @Transactional
    public UsersEntity register(UserRequest request) {
        String login = request.login().trim();
        LoginRules.requireShareable(login);
        if (userRepo.findByLogin(login).isPresent()) {
            throw loginInUse();
        }

        UsersEntity user = new UsersEntity();
        user.setLogin(login);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setPendingEmail(request.email());
        try {
            userRepo.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            // The unique index also protects concurrent registrations.
            throw loginInUse();
        }
        userPreferencesService.createForUser(user.getId(), request.language(), request.currency());
        return user;
    }

    static ApiException loginInUse() {
        return new ApiException(HttpStatus.CONFLICT, "LOGIN_TAKEN", "That login is already in use. Please choose another.");
    }
}
