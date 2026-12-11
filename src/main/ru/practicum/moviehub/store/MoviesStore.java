package ru.practicum.moviehub.store;

import ru.practicum.moviehub.model.Movie;
import ru.practicum.moviehub.model.MovieCreateRequest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class MoviesStore {

    private final Map<Integer, Movie> movies = new HashMap<>();
    private int nextId = 1;

    // Получение всех фильмов
    public List<Movie> getAllMovies() {
        return new ArrayList<>(movies.values());
    }

    // Получить фильм по ID
    public Optional<Movie> getMovieByID(int id) {
        return Optional.ofNullable(movies.get(id));
    }

    // Добавить новый фильм и присвоить ему ID
    public Movie addMovie(MovieCreateRequest movieCreateRequest) {
        Movie newMovie = new Movie(
                nextId++,
                movieCreateRequest.title(),
                movieCreateRequest.year()
        );

        movies.put(newMovie.id(), newMovie);

        return newMovie;
    }

    // Удалить фильм по ID
    public Optional<Movie> delMovieByID(int id) {
        return Optional.ofNullable(movies.remove(id));
    }

    // Для тестов полная очистка хранилища
    public void clear() {
        movies.clear();
        nextId = 1;
    }

    // Получить фильмы по году выпуска
    public List<Movie> getMoviesByYear(int year) {
        List<Movie> result = new ArrayList<>();

        for (Movie movie : movies.values()) {
            if (movie.year() == year) {
                result.add(movie);
            }
        }

        return result;
    }
}