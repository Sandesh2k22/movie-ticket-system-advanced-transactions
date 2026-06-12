package com.movieticket.app.controller;

import com.movieticket.app.entity.Movie;
import com.movieticket.app.entity.Seat;
import com.movieticket.app.service.MovieService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/movies")
@RequiredArgsConstructor
public class MovieController {

    private final MovieService movieService;

    @GetMapping
    public List<Movie> getAllMovies() {
        return movieService.getAllMovies();
    }

    @GetMapping("/{movieId}/seats")
    public List<Seat> getAvailableSeats(@PathVariable Long movieId) {
        return movieService.getAvailableSeats(movieId);
    }
}
