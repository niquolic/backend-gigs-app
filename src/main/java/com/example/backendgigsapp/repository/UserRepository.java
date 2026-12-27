package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.entity.UsersEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UsersEntity, UUID> {

    // Same expression as the unique index users_login_key.
    @Query("select u from UsersEntity u where lower(u.login) = lower(:login)")
    Optional<UsersEntity> findByLogin(String login);

    // Same expression as the unique index users_email_key.
    @Query("select u from UsersEntity u where lower(u.email) = lower(:email)")
    Optional<UsersEntity> findByEmail(String email);
}
