package com.github.enerccio.spicychat.push;

import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

/** Sends a push to Apple's server (HTTP/2, with a token signed by the key of the team). */
public class Apns {

    static final String PRODUCTION = "https://api.push.apple.com";
    static final String SANDBOX = "https://api.sandbox.push.apple.com";
    /** Apple takes a token for an hour, and no new one more often than every 20 minutes. */
    private static final Duration TOKEN_AGE = Duration.ofMinutes(45);

    /** What Apple answered. */
    public enum Result {
        SENT,
        /** The app is not on the phone any more, or the token is of another app or server. */
        GONE,
        /** Apple did not take it; {@link Refused} has the reason. */
        REFUSED
    }

    public record Answer(Result result, String reason) {
    }

    private record Signed(PushSettings settings, String token, long at) {
    }

    @Autowired
    private InferenceServices inferenceServices;

    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).connectTimeout(Duration.ofSeconds(15)).build();
    /** A server in place of Apple's two, null for theirs. */
    private String server;
    private Signed signed;

    /** For tests and for trying pushes in the Simulator; blank for Apple's. */
    public void setServer(String server) {
        this.server = StringUtils.stripToNull(server);
    }

    /**
     * @param collapse the push takes the place of an earlier one with the same id
     * @param payload  the JSON, at most 4 KB
     */
    public Answer send(PushSettings settings, String token, boolean sandbox, String collapse, String payload) throws IOException, InterruptedException {
        Answer answer = post(settings, token, sandbox, collapse, payload);
        if ("ExpiredProviderToken".equals(answer.reason())) {
            synchronized (this) {
                signed = null;
            }
            answer = post(settings, token, sandbox, collapse, payload);
        }
        return answer;
    }

    private Answer post(PushSettings settings, String token, boolean sandbox, String collapse, String payload) throws IOException, InterruptedException {
        String host = server != null ? server : sandbox ? SANDBOX : PRODUCTION;
        HttpRequest request = HttpRequest.newBuilder(URI.create(host + "/3/device/" + token)).timeout(Duration.ofSeconds(30))
                .header("authorization", "bearer " + authorization(settings)).header("apns-topic", settings.topic()).header("apns-push-type", "alert")
                .header("apns-priority", "10").header("apns-collapse-id", collapse).header("apns-expiration", String.valueOf(System.currentTimeMillis() / 1000 + 24 * 3600))
                .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 200) {
            return new Answer(Result.SENT, null);
        }
        String reason = reason(response);
        boolean gone = response.statusCode() == 410 || "BadDeviceToken".equals(reason) || "Unregistered".equals(reason) || "DeviceTokenNotForTopic".equals(reason);
        return new Answer(gone ? Result.GONE : Result.REFUSED, reason);
    }

    private static String reason(HttpResponse<String> response) {
        try {
            return JsonParser.parseString(response.body()).getAsJsonObject().get("reason").getAsString();
        } catch (RuntimeException e) {
            return "HTTP " + response.statusCode();
        }
    }

    private synchronized String authorization(PushSettings settings) {
        long now = System.currentTimeMillis();
        if (signed == null || !signed.settings().equals(settings) || now - signed.at() > TOKEN_AGE.toMillis()) {
            JsonObject header = new JsonObject();
            header.addProperty("alg", "ES256");
            header.addProperty("kid", settings.pushKeyId().strip());
            JsonObject claims = new JsonObject();
            claims.addProperty("iss", settings.pushTeam().strip());
            claims.addProperty("iat", now / 1000);
            String text = base64(new Gson().toJson(header).getBytes(StandardCharsets.UTF_8)) + "." + base64(new Gson().toJson(claims).getBytes(StandardCharsets.UTF_8));
            try {
                Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
                signature.initSign(key(inferenceServices.revealSecret(settings.protectedPushKey())));
                signature.update(text.getBytes(StandardCharsets.UTF_8));
                signed = new Signed(settings, text + "." + base64(signature.sign()), now);
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("The key for the push notifications could not be used", e);
            }
        }
        return signed.token();
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Reads the text of a {@code .p8} file.
     *
     * @throws IllegalArgumentException when it is no such key; the text is not in the message
     */
    public static PrivateKey key(String text) {
        try {
            String body = StringUtils.defaultString(text).replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "").replaceAll("\\s", "");
            return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(body)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException("This is no key of Apple's push service: the text of the .p8 file is needed, with its first and last line");
        }
    }
}
