package ru.practicum.moviehub.http;

import com.sun.net.httpserver.HttpServer;
import ru.practicum.moviehub.store.MoviesStore;

import java.io.IOException;
import java.net.InetSocketAddress;

public class MoviesServer {
    private final HttpServer httpServer;

    public MoviesServer(MoviesStore moviesStore, int port) {
        try {
            httpServer = HttpServer.create();
            httpServer.bind(new InetSocketAddress(port), 0);
            httpServer.createContext("/movies", new MoviesHandler(moviesStore));

        } catch (IOException e) {
            throw new RuntimeException("Ошибка при создании сервера:", e);
        }
    }

    public void start() {
        httpServer.start();
        System.out.println("Сервер успешно запущен");
    }

    public void stop() {
        httpServer.stop(0);
        System.out.println("Сервер успешно остановлен");
    }
}