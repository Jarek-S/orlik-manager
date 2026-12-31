package pl.net.orlik.group.internal;

/** What a person is like, each part optional ({@code null}: not given). */
public record PlayerDetails(Integer birthYear, Integer heightCm, Integer weightKg) {
}
