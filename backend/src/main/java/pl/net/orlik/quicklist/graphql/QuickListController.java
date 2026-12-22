package pl.net.orlik.quicklist.graphql;

import static pl.net.orlik.common.UserText.Kind.LINE;
import static pl.net.orlik.common.UserText.Kind.LINES;
import static pl.net.orlik.common.UserText.Kind.NAME;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;
import pl.net.orlik.common.AllowedText;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.common.graphql.Visitor;
import pl.net.orlik.match.MatchDetails;
import pl.net.orlik.match.MatchView;
import pl.net.orlik.match.TeamSide;
import pl.net.orlik.quicklist.internal.QuickListView;
import pl.net.orlik.quicklist.internal.QuickLists;

/** {@code quicklist.graphqls}: the quick list for visitors without an account. */
@Controller
class QuickListController {

    /** Fewer is no match worth a list (decision 2026-12-05); older lists may have fewer, the database allows any. */
    static final int MIN_PLACES = 8;

    private final QuickLists quickLists;

    QuickListController(QuickLists quickLists) {
        this.quickLists = quickLists;
    }

    record CreateQuickListInput(
            @NotNull LocalDate date,
            @NotNull LocalTime time,
            @NotBlank @Size(max = 120) @AllowedText(LINE) String venue,
            @Min(MIN_PLACES) @Max(50) int signupLimit,
            @Size(max = 500) @AllowedText(LINES) String note,
            boolean repeatsWeekly,
            @Size(max = 40) @AllowedText(NAME) String organizerName,
            @NotBlank String humanCheck) {
    }

    record UpdateQuickListInput(
            @NotBlank @Size(max = 16) String token,
            @NotNull LocalDate date,
            @NotNull LocalTime time,
            @NotBlank @Size(max = 120) @AllowedText(LINE) String venue,
            @Min(MIN_PLACES) @Max(50) int signupLimit,
            @Size(max = 500) @AllowedText(LINES) String note,
            boolean repeatsWeekly) {
    }

    record SignUpForQuickListInput(
            @NotBlank @Size(max = 16) String token,
            @NotBlank @Size(max = 40) @AllowedText(NAME) String name,
            @NotBlank String humanCheck) {
    }

    record CreatedQuickList(QuickListView list, String organizerToken) {
    }

    @QueryMapping
    QuickListView quickList(@Argument String token, @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.find(token, visitor);
    }

    @MutationMapping
    CreatedQuickList createQuickList(@Argument @Valid CreateQuickListInput input,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        QuickLists.Created created = quickLists.create(
                new MatchDetails(input.date(), input.time(), input.venue(), input.signupLimit(), input.note()),
                input.repeatsWeekly(), input.organizerName(), input.humanCheck(), visitor);
        return new CreatedQuickList(created.list(), created.organizerToken());
    }

    @MutationMapping
    QuickListView signUpForQuickList(@Argument @Valid SignUpForQuickListInput input,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.signUp(input.token(), input.name(), input.humanCheck(), visitor);
    }

    @MutationMapping
    QuickListView withdrawFromQuickList(@Argument String token, @Argument UUID signupId,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.withdraw(token, signupId, visitor);
    }

    @MutationMapping
    QuickListView claimQuickList(@Argument @Size(max = 64) String organizerToken,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.claim(organizerToken, visitor);
    }

    @MutationMapping
    QuickListView addToQuickList(@Argument String token, @Argument @NotBlank @Size(max = 40) @AllowedText(NAME) String name,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.addByOrganizer(token, name, visitor);
    }

    @MutationMapping
    QuickListView removeFromQuickList(@Argument String token, @Argument UUID signupId,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.removeByOrganizer(token, signupId, visitor);
    }

    @MutationMapping
    QuickListView updateQuickList(@Argument @Valid UpdateQuickListInput input,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.update(input.token(),
                new MatchDetails(input.date(), input.time(), input.venue(), input.signupLimit(), input.note()),
                input.repeatsWeekly(), visitor);
    }

    @MutationMapping
    QuickListView closeQuickListSignups(@Argument String token, @Argument boolean closed,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.closeSignups(token, closed, visitor);
    }

    @MutationMapping
    String renewQuickListOrganizerLink(@Argument String token,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.renewOrganizerLink(token, visitor);
    }

    @MutationMapping
    QuickListView assignQuickListTeam(@Argument String token, @Argument UUID signupId, @Argument TeamSide side,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.assignToTeam(token, signupId, side, visitor);
    }

    @MutationMapping
    QuickListView drawQuickListTeams(@Argument String token,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.drawTeams(token, visitor);
    }

    @MutationMapping
    QuickListView clearQuickListTeams(@Argument String token,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.clearTeams(token, visitor);
    }

    @MutationMapping
    QuickListView renameQuickListTeam(@Argument String token, @Argument @NotNull TeamSide side,
            @Argument @Size(max = 30) @AllowedText(NAME) String name, @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.renameTeam(token, side, name, visitor);
    }

    @MutationMapping
    QuickListView publishQuickListLineups(@Argument String token, @Argument boolean published,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.publishLineups(token, published, visitor);
    }

    @MutationMapping
    QuickListView chooseQuickListSelector(@Argument String token, @Argument UUID signupId,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.chooseSelector(token, signupId, visitor);
    }

    @MutationMapping
    String renewQuickListSelectorLink(@Argument String token,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.renewSelectorLink(token, visitor);
    }

    @MutationMapping
    QuickListView claimQuickListSelector(@Argument @Size(max = 64) String selectorToken,
            @ContextValue(name = Visitor.CONTEXT_KEY) Visitor visitor) {
        return quickLists.claimSelector(selectorToken, visitor);
    }

    /** The instant with the Polish offset of that day (+01:00 in winter, +02:00 in summer). */
    @SchemaMapping(typeName = "QuickListMatch")
    OffsetDateTime startsAt(MatchView match) {
        return match.startsAt().atZone(PlatformTime.ZONE).toOffsetDateTime();
    }
}
