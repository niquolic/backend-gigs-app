package com.example.backendgigsapp.dto;

import java.time.Instant;

/** Receipt of a withdrawal. The amount is in cents or pence. */
public record WithdrawalResponse(Instant declaredAt, long refunded, String currency, String email, boolean emailSent) {
}
