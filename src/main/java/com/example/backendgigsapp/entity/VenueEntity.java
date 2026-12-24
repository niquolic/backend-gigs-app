package com.example.backendgigsapp.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "venues")
public class VenueEntity {

    @Id
    private UUID id;

    private String name;

    private String city;

    private String country;
}
