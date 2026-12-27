package com.example.backendgigsapp.email;

public record EmailMessage(String to, String subject, String text, String html) {
}
