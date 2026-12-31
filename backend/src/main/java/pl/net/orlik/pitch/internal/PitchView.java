package pl.net.orlik.pitch.internal;

import java.util.UUID;

/** @param address {@code null}: not given */
public record PitchView(UUID id, String name, String address, PitchSurface surface) {
}
