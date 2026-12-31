package pl.net.orlik.pitch;

/**
 * Where a match on a pitch is played.
 *
 * @param address {@code null}: not given
 */
public record PitchPlace(String name, String address) {
}
