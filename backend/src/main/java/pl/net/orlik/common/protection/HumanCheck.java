package pl.net.orlik.common.protection;

/**
 * The anti-bot check of a form (Cloudflare Turnstile): the page gets a one-time token from the widget and sends it
 * with the operation; the backend asks Cloudflare whether it is valid. Throws {@code HUMAN_CHECK_FAILED} when not.
 */
public interface HumanCheck {

    /**
     * @param token   the widget's response (one use, a few minutes); a missing token fails
     * @param address the client's IP address, sent to Cloudflare as an extra signal
     */
    void verify(String token, String address);
}
