package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.entity.UserPreferencesEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserPreferencesRepository extends JpaRepository<UserPreferencesEntity, UUID> {
}
