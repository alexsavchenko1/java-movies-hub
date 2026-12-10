package ru.practicum.moviehub.http;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.sun.net.httpserver.HttpExchange;
import ru.practicum.moviehub.model.Movie;
import ru.practicum.moviehub.model.MovieCreateRequest;
import ru.practicum.moviehub.store.MoviesStore;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class MoviesHandler extends BaseHttpHandler {
    private final MoviesStore moviesStore;
    private static final Gson GSON = new Gson();

    public MoviesHandler(MoviesStore moviesStore) {
        this.moviesStore = moviesStore;
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();

        System.out.println("Началась обработка " + method + " "
                + path + " запроса от клиента.");

        String[] ps = path.split("/", -1);

        // Определим тип запрашиваемого ресурса
        boolean isCollection = path.equals("/movies");
        boolean isMovie = ps.length == 3
                && ps[1].equals("movies")
                && !ps[2].isEmpty();

        // Проверим корректность пути
        if (!isCollection && !isMovie) {
            sendJson(ex, 404, "{\"error\":\"Некорректный путь\"}");
            return;
        }

        // Проверим допустимость HTTP-метода для ресурса
        if ((isCollection && method.equals("DELETE"))
                || (isMovie && method.equals("POST"))) {
            ex.getResponseHeaders().set("Allow",
                    isCollection ? "GET, POST" : "GET, DELETE");
            sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        switch (method) {
            // GET
            case "GET" -> handleGet(ex, ps);

            // POST
            case "POST" -> handlePost(ex);

            // DELETE
            case "DELETE" -> handleDelete(ex, ps);

            // Неподдерживаемый метод
            default -> {
                ex.getResponseHeaders().set("Allow",
                        isCollection ? "GET, POST" : "GET, DELETE");
                sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            }
        }
    }

    // Обработка метода GET (общий метод)
    private void handleGet(HttpExchange ex, String[] ps) throws IOException {
        switch (ps.length) {
            case 2 -> {
                String query = ex.getRequestURI().getQuery();

                if (query == null) {
                    // Получим все фильмы
                    List<Movie> movies = moviesStore.getAllMovies();
                    sendJson(ex, 200, GSON.toJson(movies));
                } else {
                    // Получим фильмы по году выпуска
                    handleGetByYear(ex, query);
                }
            }
            case 3 -> {
                // Запрос GET /movies/{id}
                handleGetById(ex, ps[2]);
            }
            default -> sendJson(ex, 404, "{\"error\":\"Некорректный путь\"}");
        }
    }

    // Отдельный метод для получения фильма по ID
    private void handleGetById(HttpExchange ex, String idStr) throws IOException {
        // Преобразуем строковый идентификатор в число
        int id;

        try {
            id = Integer.parseInt(idStr);
        } catch (NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"Некорректный ID\"}");
            return;
        }

        Optional<Movie> movie = moviesStore.getMovieByID(id);

        if (movie.isEmpty()) {
            sendJson(ex, 404, "{\"error\":\"Фильм не найден\"}");
            return;
        }

        // Извлечём фильм из Optional и отправим клиенту
        sendJson(ex, 200, GSON.toJson(movie.get()));
    }

    // Обработка метода POST
    private void handlePost(HttpExchange ex) throws IOException {
        // Проверим заголовок Content-Type запроса
        String contentType = ex.getRequestHeaders().getFirst("Content-Type");

        if (contentType == null
                || !contentType.split(";", 2)[0].trim().equalsIgnoreCase("application/json")) {
            sendJson(ex, 415, "{\"error\":\"Unsupported Media Type\"}");
            return;
        }

        // Получим тело запроса и преобразуем байты в строку в формате JSON
        InputStream inputStream = ex.getRequestBody();
        byte[] bytes = inputStream.readAllBytes();
        String json = new String(bytes, StandardCharsets.UTF_8);

        // Десериализуем JSON в объект MovieCreateRequest
        MovieCreateRequest movie;

        try {
            movie = GSON.fromJson(json, MovieCreateRequest.class);
        } catch (JsonSyntaxException e) {
            sendJson(ex, 400, "{\"error\":\"Некорректный JSON\"}");
            return;
        }

        if (movie == null) {
            sendJson(ex, 400, "{\"error\":\"Отсутствуют данные фильма\"}");
            return;
        }

        // По ТЗ проверим тело запроса
        List<String> details = new ArrayList<>();
        int maxYear = Year.now().getValue() + 1;

        if (movie.title() == null || movie.title().isBlank()) {
            details.add("название не должно быть пустым");
        } else if (movie.title().length() > 100) {
            details.add("название не должно превышать 100 символов");
        }

        if (movie.year() < 1888 || movie.year() > maxYear) {
            details.add("год должен быть между 1888 и " + maxYear);
        }

        // Если обнаружены ошибки валидации, вернём их клиенту
        if (!details.isEmpty()) {
            String errorJson = GSON.toJson(Map.of(
                    "error", "Ошибка валидации",
                    "details", details
            ));
            sendJson(ex, 422, errorJson);
            return;
        }

        // Добавим фильм в хранилище
        Movie newMovie = moviesStore.addMovie(movie);

        // Сериализуем сохранённый фильм и отправим ответ клиенту
        sendJson(ex, 201, GSON.toJson(newMovie));
    }

    // Обработка метода DELETE
    private void handleDelete(HttpExchange ex, String[] ps) throws IOException {
        // Проверим корректность пути запроса
        if (ps.length != 3) {
            sendJson(ex, 404, "{\"error\":\"Некорректный путь\"}");
            return;
        }

        // Преобразуем строковый идентификатор в число
        int id;

        try {
            id = Integer.parseInt(ps[2]);
        } catch (NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"Некорректный ID\"}");
            return;
        }

        // Удалим фильм из хранилища
        Optional<Movie> deletedMovie = moviesStore.delMovieByID(id);

        // Проверим, существовал ли фильм
        if (deletedMovie.isEmpty()) {
            sendJson(ex, 404, "{\"error\":\"Фильм не найден\"}");
            return;
        }

        // Отправим ответ без тела
        sendNoContent(ex);
    }

    // Получение фильмов по году выпуска
    private void handleGetByYear(HttpExchange ex, String query) throws IOException {
        // Проверим название параметра запроса
        if (!query.startsWith("year=")) {
            sendJson(ex, 400, "{\"error\":\"Некорректный параметр запроса -- 'year'\"}");
            return;
        }

        // Извлечём год из строки запроса
        int year;

        try {
            year = Integer.parseInt(query.substring(5));
        } catch (NumberFormatException e) {
            sendJson(ex, 400, "{\"error\":\"Некорректный параметр запроса -- 'year'\"}");
            return;
        }
        /*
        // Проверим допустимый диапазон года
        if (year < 1888 || year > Year.now().getValue() + 1) {
            sendJson(ex, 400, "{\"error\":\"Некорректный параметр запроса -- 'year'\"}");
            return;
        }
        */

        // Получим фильмы за указанный год
        List<Movie> movies = moviesStore.getMoviesByYear(year);

        // Сериализуем список и отправим ответ клиенту
        sendJson(ex, 200, GSON.toJson(movies));
    }


}
