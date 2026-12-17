package de.hausakte.processing.domain;

public record Punkt(double x, double y) {
    double abstand(Punkt anderer) {
        return Math.hypot(x - anderer.x, y - anderer.y);
    }
}
