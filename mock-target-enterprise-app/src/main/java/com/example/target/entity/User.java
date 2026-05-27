package com.example.target.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

/**
 * JPA Entity representing a User in the database.
 * This entity demonstrates a potential mismatch scenario where the @Column annotation
 * references "phone" but the database column has been renamed to "mobile_number".
 */
@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "email", nullable = false, unique = true, length = 100)
    private String email;

    /**
     * Phone number field - Note: The @Column annotation still references "phone"
     * but the database migration V2__rename_phone_column.sql renames it to "mobile_number".
     * This mismatch should be detected by the guardrail system.
     */
    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "first_name", length = 50)
    private String firstName;

    @Column(name = "last_name", length = 50)
    private String lastName;

    @Column(name = "active")
    private Boolean active = true;
}

// Made with Bob
