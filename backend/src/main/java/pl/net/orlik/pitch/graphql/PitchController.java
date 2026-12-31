package pl.net.orlik.pitch.graphql;

import static pl.net.orlik.common.UserText.Kind.LINE;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.common.AllowedText;
import pl.net.orlik.pitch.internal.PitchSurface;
import pl.net.orlik.pitch.internal.PitchView;
import pl.net.orlik.pitch.internal.Pitches;

/** {@code pitch.graphqls}. */
@Controller
class PitchController {

    private final Pitches pitches;

    PitchController(Pitches pitches) {
        this.pitches = pitches;
    }

    record PitchInput(
            @NotBlank @Size(max = 60) @AllowedText(LINE) String name,
            @Size(max = 120) @AllowedText(LINE) String address,
            @NotNull PitchSurface surface) {
    }

    @QueryMapping
    List<PitchView> groupPitches(@Argument UUID groupId, @AuthenticationPrincipal CurrentAccount account) {
        return pitches.inGroup(groupId, account);
    }

    @MutationMapping
    List<PitchView> addPitch(@Argument UUID groupId, @Argument @Valid PitchInput input,
                             @AuthenticationPrincipal CurrentAccount account) {
        return pitches.add(groupId, input.name(), input.address(), input.surface(), account);
    }

    @MutationMapping
    List<PitchView> updatePitch(@Argument UUID pitchId, @Argument @Valid PitchInput input,
                                @AuthenticationPrincipal CurrentAccount account) {
        return pitches.update(pitchId, input.name(), input.address(), input.surface(), account);
    }

    @MutationMapping
    List<PitchView> deletePitch(@Argument UUID pitchId, @AuthenticationPrincipal CurrentAccount account) {
        return pitches.delete(pitchId, account);
    }
}
