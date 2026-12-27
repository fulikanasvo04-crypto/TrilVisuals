package dev.tril.account;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import org.lwjgl.glfw.GLFW;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

/** Official device-code flow: Microsoft, Xbox Live, XSTS, Minecraft. */
public final class MicrosoftAuth {
    /** "hint|value" shown under the button. */
    public static volatile String status = "";
    private static volatile boolean busy;
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    public static void login(String clientId) {
        if (busy) return;
        if (clientId.length() < 36) {
            status = "Azure Client ID: 36 символов";
            return;
        }
        busy = true;
        status = "Подключение…";
        Thread thread = new Thread(() -> {
            try {
                run(clientId);
            } catch (Exception e) {
                status = "Ошибка входа|" + e.getMessage();
            } finally {
                busy = false;
            }
        }, "tril-auth");
        thread.setDaemon(true);
        thread.start();
    }

    private static void run(String id) throws Exception {
        String base = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
        JsonObject code = form(base + "devicecode", "client_id=" + enc(id) + "&scope=" + enc("XboxLive.signin"));
        if (!code.has("user_code")) throw new IllegalStateException("неверный Client ID");
        String userCode = code.get("user_code").getAsString();
        status = "Код скопирован, введите на " + code.get("verification_uri").getAsString() + "|" + userCode;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> GLFW.glfwSetClipboardString(mc.getWindow().handle(), userCode));

        String token = null;
        long end = System.currentTimeMillis() + code.get("expires_in").getAsLong() * 1000;
        while (token == null && System.currentTimeMillis() < end) {
            Thread.sleep(code.get("interval").getAsLong() * 1000 + 500);
            JsonObject r = form(base + "token", "grant_type=urn:ietf:params:oauth:grant-type:device_code&client_id=" + enc(id)
                    + "&device_code=" + enc(code.get("device_code").getAsString()));
            if (r.has("access_token")) token = r.get("access_token").getAsString();
            else if (!r.get("error").getAsString().equals("authorization_pending")) throw new IllegalStateException(r.get("error").getAsString());
        }
        if (token == null) throw new IllegalStateException("код истёк");

        status = "Вход в Xbox…";
        JsonObject xbl = post("https://user.auth.xboxlive.com/user/authenticate", "{\"Properties\":{\"AuthMethod\":\"RPS\",\"SiteName\":\"user.auth.xboxlive.com\",\"RpsTicket\":\"d="
                + token + "\"},\"RelyingParty\":\"http://auth.xboxlive.com\",\"TokenType\":\"JWT\"}");
        JsonObject xsts = post("https://xsts.auth.xboxlive.com/xsts/authorize", "{\"Properties\":{\"SandboxId\":\"RETAIL\",\"UserTokens\":[\""
                + xbl.get("Token").getAsString() + "\"]},\"RelyingParty\":\"rp://api.minecraftservices.com/\",\"TokenType\":\"JWT\"}");
        String hash = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();
        JsonObject login = post("https://api.minecraftservices.com/authentication/login_with_xbox",
                "{\"identityToken\":\"XBL3.0 x=" + hash + ";" + xsts.get("Token").getAsString() + "\"}");
        if (!login.has("access_token")) throw new IllegalStateException("Mojang отклонил приложение (нужно одобрение)");
        String access = login.get("access_token").getAsString();
        JsonObject profile = send(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile"))
                .header("Authorization", "Bearer " + access).build());
        if (!profile.has("name")) throw new IllegalStateException("на аккаунте нет Minecraft");
        String name = profile.get("name").getAsString();
        UUID uuid = UUID.fromString(profile.get("id").getAsString()
                .replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
        mc.execute(() -> Accounts.addMicrosoft(new User(name, uuid, access, Optional.empty(), Optional.empty())));
        status = "Готово|" + name;
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static JsonObject form(String url, String body) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    private static JsonObject post(String url, String body) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    private static JsonObject send(HttpRequest request) throws Exception {
        String body = HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body();
        if (body.isBlank()) throw new IllegalStateException("пустой ответ " + request.uri().getHost());
        return JsonParser.parseString(body).getAsJsonObject();
    }
}
