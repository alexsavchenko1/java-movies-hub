package ru.practicum.moviehub.http;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.practicum.moviehub.model.Movie;
import ru.practicum.moviehub.model.MovieCreateRequest;
import ru.practicum.moviehub.store.MoviesStore;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Year;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MoviesApiTest {
    private static final String BASE = "http://localhost:8081"; // Для тестов — 8081
    private static MoviesServer server;
    private static HttpClient client;
    private static MoviesStore moviesStore;
    private static final Gson GSON = new Gson();

    @BeforeAll
    static void beforeAll() {
        moviesStore = new MoviesStore();

        server = new MoviesServer(moviesStore, 8081);
        server.start();

        client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    @AfterAll
    static void afterAll() {
        if (server != null) {
            server.stop();
        }
    }

    @BeforeEach
    void beforeEach() {
        moviesStore.clear();
    }

    @Test
    void getMovies_whenEmpty_returnsEmptyArray() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .GET()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertEquals(200, resp.statusCode(), "GET /movies должен вернуть 200");

        String contentTypeHeaderValue =
                resp.headers().firstValue("Content-Type").orElse("");

        assertEquals("application/json; charset=UTF-8", contentTypeHeaderValue,
                "Content-Type должен содержать формат данных и кодировку");

        String body = resp.body().trim();

        assertEquals("[]", body, "Ожидается пустой JSON-массив");
    }

    @Test
    void getMovies_whenNotEmpty_returnsMovies() throws Exception {
        // Заполняем хранилище после очистки в @BeforeEach
        Movie savedMovie = moviesStore.addMovie(
                new MovieCreateRequest("Sanek", 2004)
        );

        // Билдим запрос и получаем ответ от сервера
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .GET()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        // Чтобы идти дальше, требуется статус-код 200
        assertEquals(200, resp.statusCode(), "GET /movies должен вернуть 200");

        // По ТЗ проверим обязательный заголовок
        String contentTypeHeaderValue =
                resp.headers().firstValue("Content-Type").orElse("");

        // Content-Type должен быть "application/json; charset=UTF-8"
        assertEquals("application/json; charset=UTF-8", contentTypeHeaderValue,
                "Content-Type должен содержать формат данных и кодировку");

        // Проверим количество фильмов в ответе и совпадение с сохранённым фильмом
        String json = resp.body();
        Movie[] movies = GSON.fromJson(json, Movie[].class);

        assertEquals(1, movies.length);
        assertEquals(savedMovie, movies[0]);
    }

    @Test
    void postMovies_whenValidData_createsMovie() throws Exception {
        MovieCreateRequest movie = new MovieCreateRequest("Sanek2", 2005);
        String json = GSON.toJson(movie);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        // Получим все фильмы хранилища после отправки запроса
        List<Movie> movies = moviesStore.getAllMovies();

        assertEquals(201, resp.statusCode(), "POST /movies должен вернуть 201");
        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals(1, movies.size());
        assertEquals(movie.title(), movies.get(0).title());
        assertEquals(movie.year(), movies.get(0).year());

        // Проверим, что сервер вернул созданный фильм с присвоенным ID
        Movie responseMovie = GSON.fromJson(resp.body(), Movie.class);
        assertEquals(movies.getFirst(), responseMovie);
        assertTrue(responseMovie.id() > 0);
    }

    @Test
    void postMovies_whenEmptyTitle_returnsError() throws Exception {
        MovieCreateRequest movie = new MovieCreateRequest("", 2005);
        String json = GSON.toJson(movie);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertEquals(422, resp.statusCode());
        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals(0, moviesStore.getAllMovies().size());

        // Проверим структуру ответа с ошибкой
        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);
        assertEquals("Ошибка валидации", error.get("error").getAsString());
        assertEquals(1, error.getAsJsonArray("details").size());
        assertEquals("название не должно быть пустым",
                error.getAsJsonArray("details").get(0).getAsString());
    }

    @Test
    void postMovies_whenTooLongTitle_returnsError() throws Exception {
        MovieCreateRequest movie = new MovieCreateRequest("a".repeat(101), 2005);
        String json = GSON.toJson(movie);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertEquals(422, resp.statusCode());
        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals(0, moviesStore.getAllMovies().size());

        // Проверим структуру ответа с ошибкой
        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);
        assertEquals("Ошибка валидации", error.get("error").getAsString());
        assertEquals(1, error.getAsJsonArray("details").size());
        assertEquals("название не должно превышать 100 символов",
                error.getAsJsonArray("details").get(0).getAsString());
    }

    @Test
    void postMovies_whenYearTooEarly_returnsError() throws Exception {
        MovieCreateRequest movie = new MovieCreateRequest("Sanek", 1887);
        String json = GSON.toJson(movie);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertEquals(422, resp.statusCode());
        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals(0, moviesStore.getAllMovies().size());

        // Проверим структуру ответа с ошибкой
        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);
        assertEquals("Ошибка валидации", error.get("error").getAsString());
        assertEquals(1, error.getAsJsonArray("details").size());
        assertEquals("год должен быть между 1888 и " + (Year.now().getValue() + 1),
                error.getAsJsonArray("details").get(0).getAsString());
    }

    @Test
    void postMovies_whenYearTooLate_returnsError() throws Exception {
        int year = Year.now().getValue() + 2;
        MovieCreateRequest movie = new MovieCreateRequest("Sanek", year);
        String json = GSON.toJson(movie);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertEquals(422, resp.statusCode());
        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals(0, moviesStore.getAllMovies().size());

        // Проверим структуру ответа с ошибкой
        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);
        assertEquals("Ошибка валидации", error.get("error").getAsString());
        assertEquals(1, error.getAsJsonArray("details").size());
        assertEquals("год должен быть между 1888 и " + (year - 1),
                error.getAsJsonArray("details").get(0).getAsString());
    }

    @Test
    void postMovies_whenInvalidContentType_returnsError() throws Exception {
        MovieCreateRequest movie = new MovieCreateRequest("Sanek", 2005);
        String json = GSON.toJson(movie);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertEquals(415, resp.statusCode());
        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals(0, moviesStore.getAllMovies().size());

        // Проверим структуру ответа с ошибкой
        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);
        assertFalse(error.get("error").getAsString().isBlank());
    }

    @Test
    void postMovies_whenInvalidJson_returnsError() throws Exception {
        String json = "{\"title\":";

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertEquals(400, resp.statusCode());
        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals(0, moviesStore.getAllMovies().size());

        // Проверим структуру ответа с ошибкой
        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);
        assertFalse(error.get("error").getAsString().isBlank());
    }

    @Test
    void postMovies_whenTitleAndYearInvalid_returnsBothErrors() throws Exception {
        MovieCreateRequest movie = new MovieCreateRequest("", 1887);
        String json = GSON.toJson(movie);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertEquals(422, resp.statusCode());
        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals(0, moviesStore.getAllMovies().size());

        // Проверим структуру ответа с ошибкой
        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);
        assertEquals("Ошибка валидации", error.get("error").getAsString());
        assertEquals(2, error.getAsJsonArray("details").size());
        assertEquals("название не должно быть пустым",
                error.getAsJsonArray("details").get(0).getAsString());
        assertEquals("год должен быть между 1888 и " + (Year.now().getValue() + 1),
                error.getAsJsonArray("details").get(1).getAsString());
    }

    @Test
    void getMovieById_whenMovieExists_returnsMovie() throws Exception {
        // Добавим фильм в хранилище
        Movie savedMovie = moviesStore.addMovie(
                new MovieCreateRequest("Sanek", 2005)
        );

        // Сформируем запрос с идентификатором фильма
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies/" + savedMovie.id()))
                .GET()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        // Проверим статус-код и заголовок ответа
        assertEquals(200, resp.statusCode());

        assertEquals("application/json; charset=UTF-8",
                resp.headers().firstValue("Content-Type").orElse(""));

        // Десериализуем ответ и сравним с сохранённым фильмом
        Movie responseMovie = GSON.fromJson(resp.body(), Movie.class);

        assertEquals(savedMovie, responseMovie);
    }

    @Test
    void getMovieById_whenMovieNotFound_returnsError() throws Exception {
        // Запросим несуществующий фильм
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies/999"))
                .GET()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        // Проверим статус-код и тело ошибки
        assertEquals(404, resp.statusCode());

        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);

        assertEquals("Фильм не найден", error.get("error").getAsString());
    }

    @Test
    void deleteMovie_whenMovieExists_removesMovie() throws Exception {
        // Добавим фильм в хранилище
        Movie savedMovie = moviesStore.addMovie(
                new MovieCreateRequest("Sanek", 2005)
        );

        // Сформируем запрос на удаление фильма
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies/" + savedMovie.id()))
                .DELETE()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        // Проверим статус-код и отсутствие тела ответа
        assertEquals(204, resp.statusCode());
        assertEquals("", resp.body());

        // Проверим, что фильм действительно удалён из хранилища
        assertTrue(moviesStore.getMovieByID(savedMovie.id()).isEmpty());
    }

    @Test
    void deleteMovie_whenMovieNotFound_returnsError() throws Exception {
        // Сформируем запрос на удаление несуществующего фильма
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies/999"))
                .DELETE()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        // Проверим статус-код и тело ошибки
        assertEquals(404, resp.statusCode());

        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);

        assertEquals("Фильм не найден", error.get("error").getAsString());
    }

    @Test
    void deleteMovie_whenInvalidId_returnsError() throws Exception {
        // Передадим строку вместо числового идентификатора
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies/abc"))
                .DELETE()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        // Проверим статус-код и тело ошибки
        assertEquals(400, resp.statusCode());

        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);

        assertEquals("Некорректный ID", error.get("error").getAsString());
    }

    @Test
    void getMoviesByYear_whenMoviesExist_returnsFilteredMovies() throws Exception {
        // Добавим фильмы разных годов выпуска
        moviesStore.addMovie(new MovieCreateRequest("Sanek1", 2005));
        moviesStore.addMovie(new MovieCreateRequest("Sanek2", 2006));
        moviesStore.addMovie(new MovieCreateRequest("Sanek3", 2005));

        // Запросим фильмы за 2005 год
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies?year=2005"))
                .GET()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, resp.statusCode());

        // Десериализуем ответ
        Movie[] movies = GSON.fromJson(resp.body(), Movie[].class);

        // Проверим количество фильмов и их год выпуска
        assertEquals(2, movies.length);
        assertEquals(2005, movies[0].year());
        assertEquals(2005, movies[1].year());
    }

    @Test
    void getMoviesByYear_whenNoMatchingMovies_returnsEmptyArray() throws Exception {
        // Добавим фильм с другим годом выпуска
        moviesStore.addMovie(new MovieCreateRequest("Sanek", 2005));

        // Запросим фильмы за 2006 год
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies?year=2006"))
                .GET()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, resp.statusCode());
        assertEquals("[]", resp.body().trim());
    }

    @Test
    void getMoviesByYear_whenInvalidYear_returnsError() throws Exception {
        // Передадим строку вместо года выпуска
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies?year=abc"))
                .GET()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        assertEquals(400, resp.statusCode());

        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);

        assertEquals("Некорректный параметр запроса -- 'year'",
                error.get("error").getAsString());
    }

    @Test
    void putMovies_whenMethodNotAllowed_returnsError() throws Exception {
        // Отправим запрос с неподдерживаемым HTTP-методом
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies"))
                .PUT(HttpRequest.BodyPublishers.noBody())
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        // Проверим статус-код и тело ошибки
        assertEquals(405, resp.statusCode());

        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);

        assertEquals("Method not allowed", error.get("error").getAsString());
    }

    @Test
    void getMovieById_whenInvalidId_returnsError() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE + "/movies/abc"))
                .GET()
                .timeout(Duration.ofSeconds(3))
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        assertEquals(400, resp.statusCode());

        JsonObject error = GSON.fromJson(resp.body(), JsonObject.class);

        assertEquals("Некорректный ID", error.get("error").getAsString());
    }
}
