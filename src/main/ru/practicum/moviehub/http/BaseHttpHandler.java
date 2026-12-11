package ru.practicum.moviehub.http;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import java.util.List;
import java.util.Map;

public abstract class BaseHttpHandler implements HttpHandler {
    protected static final String CT_JSON = "application/json; charset=UTF-8";
    protected static final Gson GSON = new Gson();

    protected void sendJson(HttpExchange ex, int status, Object body) throws IOException {
        String json = GSON.toJson(body);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

        ex.getResponseHeaders().set("Content-Type", CT_JSON);
        ex.sendResponseHeaders(status, bytes.length);

        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    protected void sendNoContent(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Content-Type", CT_JSON);
        ex.sendResponseHeaders(204, -1);
        ex.close();
    }

    // Отправка ответа 400
    protected void sendBadRequest(HttpExchange ex, String message)
            throws IOException {
        sendJson(ex, 400, Map.of("error", message));
    }

    // Отправка ответа 404
    protected void sendNotFound(HttpExchange ex, String message)
            throws IOException {
        sendJson(ex, 404, Map.of("error", message));
    }

    // Отправка ответа 405
    protected void sendMethodNotAllowed(HttpExchange ex)
            throws IOException {
        sendJson(ex, 405, Map.of("error", "Method not allowed"));
    }

    // Отправка ответа 415
    protected void sendUnsupportedMediaType(HttpExchange ex)
            throws IOException {
        sendJson(ex, 415, Map.of("error", "Unsupported Media Type"));
    }

    // Отправка ответа 422
    protected void sendValidationError(HttpExchange ex, List<String> details)
            throws IOException {
        sendJson(ex, 422, Map.of(
                "error", "Ошибка валидации",
                "details", details
        ));
    }
}