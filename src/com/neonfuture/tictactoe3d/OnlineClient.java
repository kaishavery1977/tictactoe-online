package com.neonfuture.tictactoe3d;

import android.text.TextUtils;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Minimal HTTP client for the authoritative room backend. Call off the UI thread. */
public final class OnlineClient {

    private final String base;

    public OnlineClient(String baseUrl) {
        String b = baseUrl == null ? "" : baseUrl.trim();
        if (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        this.base = b;
    }

    public JSONObject createRoom(String name, int avatar) throws IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("name", name);
        body.put("avatar", avatar);
        // 75s read timeout: on free hosting a cold service can take ~1 min to wake,
        // and the platform holds the connection until it is ready.
        return post("/rooms", body, null, 10000, 75000);
    }

    public JSONObject joinRoom(String code, String name, int avatar) throws IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("name", name);
        body.put("avatar", avatar);
        return post("/rooms/" + code.trim().toUpperCase() + "/join", body, null, 10000, 75000);
    }

    /** Join a room as a read-only spectator. Server issues a separate "S" token
     *  that can never take a seat, move, vote, or set a profile. 75s read timeout
     *  like create/join — the free host may need ~1 min to wake. */
    public JSONObject spectate(String code) throws IOException, JSONException {
        return post("/rooms/" + code.trim().toUpperCase() + "/spectate", new JSONObject(),
                null, 10000, 75000);
    }

    public JSONObject state(String code, String token) throws IOException, JSONException {
        String url = base + "/rooms/" + code.trim().toUpperCase() + "?token=" + token;
        return get(url, 10000, 20000);
    }

    /** Long-poll: the server holds the request (max ~20s) until the room version
     *  changes, so opponent moves land instantly instead of on the next poll tick. */
    public JSONObject stateWait(String code, String token, int since) throws IOException, JSONException {
        String url = base + "/rooms/" + code.trim().toUpperCase()
                + "?token=" + token + "&wait=1&since=" + since;
        return get(url, 10000, 35000);
    }

    /** Cheap wake-up ping — Render free tier sleeps after 15 min idle and can take
     *  up to a minute to spin back up; call this when the ONLINE screen opens. */
    public void health() throws IOException {
        try {
            get(base + "/health", 10000, 15000);
        } catch (JSONException e) {
            throw new IOException(e.getMessage());
        }
    }

    public JSONObject move(String code, String token, int cell) throws IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("token", token);
        body.put("cell", cell);
        return post("/rooms/" + code.trim().toUpperCase() + "/move", body, token);
    }

    public JSONObject rematch(String code, String token) throws IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("token", token);
        return post("/rooms/" + code.trim().toUpperCase() + "/rematch", body, token);
    }

    public JSONObject leave(String code, String token) throws IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("token", token);
        return post("/rooms/" + code.trim().toUpperCase() + "/leave", body, token);
    }

    public JSONObject profile(String code, String token, String name, int avatar)
            throws IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("token", token);
        body.put("name", name);
        body.put("avatar", avatar);
        return post("/rooms/" + code.trim().toUpperCase() + "/profile", body, token);
    }

    private JSONObject get(String urlStr, int connTimeout, int readTimeout)
            throws IOException, JSONException {
        HttpURLConnection con = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            con.setRequestMethod("GET");
            con.setConnectTimeout(connTimeout);
            con.setReadTimeout(readTimeout);
            int code = con.getResponseCode();
            String txt = read(con, code);
            if (code != 200) {
                throw new IOException("HTTP " + code + ": " + txt);
            }
            return new JSONObject(txt);
        } finally {
            con.disconnect();
        }
    }

    private JSONObject post(String path, JSONObject body, String token)
            throws IOException, JSONException {
        return post(path, body, token, 10000, 20000);
    }

    private JSONObject post(String path, JSONObject body, String token, int connTimeout, int readTimeout)
            throws IOException, JSONException {
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection con = (HttpURLConnection) new URL(base + path).openConnection();
        try {
            con.setRequestMethod("POST");
            con.setDoOutput(true);
            con.setConnectTimeout(connTimeout);
            con.setReadTimeout(readTimeout);
            con.setRequestProperty("Content-Type", "application/json");
            if (!TextUtils.isEmpty(token)) con.setRequestProperty("X-Player-Token", token);
            con.setFixedLengthStreamingMode(payload.length);
            OutputStream os = con.getOutputStream();
            os.write(payload);
            os.close();
            int code = con.getResponseCode();
            String txt = read(con, code);
            if (code != 200 && code != 201) {
                String msg = txt;
                try { msg = new JSONObject(txt).optString("error", txt); } catch (Exception ignored) {}
                throw new IOException("HTTP " + code + ": " + msg);
            }
            return new JSONObject(txt);
        } finally {
            con.disconnect();
        }
    }

    private static String read(HttpURLConnection con, int code) throws IOException {
        java.io.InputStream is = code >= 200 && code < 300
                ? con.getInputStream() : con.getErrorStream();
        if (is == null) return "";
        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        return sb.toString();
    }
}
