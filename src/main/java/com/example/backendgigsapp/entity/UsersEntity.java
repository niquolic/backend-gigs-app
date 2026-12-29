package com.example.backendgigsapp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

import java.util.UUID;

@Getter
@Setter
@Entity
// Writes only what changed: two simultaneous requests must not undo each other, such as a new password.
@DynamicUpdate
@Table(name = "users")
public class UsersEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String login;

    @Column(name = "password_hash")
    private String passwordHash;

    /** Confirmed address, or null. */
    private String email;

    /** Address waiting for its confirmation link to be used, or null. */
    @Column(name = "pending_email")
    private String pendingEmail;

    @Column(name = "session_version")
    private int sessionVersion;

    @Column(name = "profile_public")
    private boolean profilePublic;

    @Column(name = "profile_show_reviews")
    private boolean profileShowReviews;

    @Column(name = "profile_show_upcoming")
    private boolean profileShowUpcoming;

    /** The badge itself also needs a subscription. */
    @Column(name = "profile_show_support")
    private boolean profileShowSupport = true;
}
