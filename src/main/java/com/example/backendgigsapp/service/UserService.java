package com.example.backendgigsapp.service;

import com.example.backendgigsapp.entity.UsersEntity;
import com.example.backendgigsapp.repository.UserRepository;
import com.example.backendgigsapp.request.UserRequest;
import com.example.backendgigsapp.security.JwtService;
import com.example.backendgigsapp.security.RevokedTokenService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

@Service
public class UserService {

    private final UserRepository userRepo;
    private final UserPreferencesService userPreferencesService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RevokedTokenService revokedTokenService;

    public UserService(UserRepository userRepo, UserPreferencesService userPreferencesService,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       RevokedTokenService revokedTokenService) {
        this.userRepo = userRepo;
        this.userPreferencesService = userPreferencesService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.revokedTokenService = revokedTokenService;
    }

    public String login(UserRequest request) {
        UsersEntity user = userRepo.findByLogin(request.login().trim())
                .orElseThrow(() -> new NoSuchElementException("Invalid credentials."));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new NoSuchElementException("Invalid credentials.");
        }
        return jwtService.generateToken(user.getLogin(), user.getId());
    }

    public void logout(String token) {
        revokedTokenService.revoke(token);
    }

    @Transactional
    public void register(UserRequest request) {
        String login = request.login().trim();
        if (userRepo.findByLogin(login).isPresent()) {
            throw loginInUse();
        }

        UsersEntity user = new UsersEntity();
        user.setLogin(login);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        try {
            userRepo.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            // The unique index also protects concurrent registrations.
            throw loginInUse();
        }
        userPreferencesService.createForUser(user.getId(), request.language(), request.currency());
    }

    private IllegalArgumentException loginInUse() {
        return new IllegalArgumentException("That login is already in use. Please choose another.");
    }
}
