package com.movieticket.app.service;

import com.movieticket.app.entity.Movie;
import com.movieticket.app.entity.Seat;
import com.movieticket.app.entity.SeatStatus;
import com.movieticket.app.exception.ResourceNotFoundException;
import com.movieticket.app.repository.MovieRepository;
import com.movieticket.app.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MovieService {

    private final MovieRepository movieRepository;
    private final SeatRepository seatRepository;

    // Plain read-only lookups - no @Transactional needed for a single query;
    // there is nothing here to commit or roll back.
    public List<Movie> getAllMovies() {
        return movieRepository.findAll();
    }

    public List<Seat> getAvailableSeats(Long movieId) {
        if (!movieRepository.existsById(movieId)) {
            throw new ResourceNotFoundException("Movie not found with id: " + movieId);
        }
        return seatRepository.findByMovieIdAndStatus(movieId, SeatStatus.AVAILABLE);
    }
}
