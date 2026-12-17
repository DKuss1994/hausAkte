package de.hausakte.classification.domain;

import java.util.List;

public record ArtKandidat(String art, double punkte, List<String> gruende) {
}
