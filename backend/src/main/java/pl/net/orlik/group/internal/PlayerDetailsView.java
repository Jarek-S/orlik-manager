package pl.net.orlik.group.internal;

/** {@link PlayerDetails} for somebody who may see them; {@code shared}: the whole group may. */
public record PlayerDetailsView(Integer birthYear, Integer heightCm, Integer weightKg, boolean shared) {

    static PlayerDetailsView of(PlayerDetails details, boolean shared) {
        return new PlayerDetailsView(details.birthYear(), details.heightCm(), details.weightKg(), shared);
    }
}
