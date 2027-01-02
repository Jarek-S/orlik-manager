package pl.net.orlik.match.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Goals of the first and the second team. */
@Embeddable
public record Score(@Column(name = "score_home") Integer home, @Column(name = "score_away") Integer away) {
}
