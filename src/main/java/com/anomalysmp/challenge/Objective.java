package com.anomalysmp.challenge;

public record Objective(String id, ObjectiveType type, String target, int amount, String description) {
}
