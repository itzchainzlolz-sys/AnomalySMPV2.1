package com.anomalysmp.challenge;

import com.anomalysmp.anomaly.AnomalyType;

import java.util.List;

public record Challenge(AnomalyType anomaly, String title, List<Objective> objectives) {
}
