package pl.net.orlik.common;

/**
 * A stable error code sent to clients in {@code extensions.code} — the frontend translates it (Transloco key
 * {@code errors.<code>}), the notebook may react to it. Codes are part of the API contract: never rename one.
 * A new code needs its translation in {@code frontend/public/i18n/{pl,en,de}.json} and an entry in the frontend's
 * {@code translations.spec.ts}; without one the user sees a general message.
 * <p>
 * Implemented by enums: {@link CommonErrorCode} for errors of every module, and a module's own enum (e.g.
 * {@code GroupErrorCode}) for its domain rules. Constant names are the codes, so they must be unique across modules.
 */
public interface ErrorCode {

    /** The code, e.g. {@code ACCESS_DENIED}; for an enum its constant name. */
    String name();

    ErrorCategory category();
}
