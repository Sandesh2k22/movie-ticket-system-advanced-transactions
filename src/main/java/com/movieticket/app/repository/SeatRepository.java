package com.movieticket.app.repository;

import com.movieticket.app.entity.Seat;
import com.movieticket.app.entity.SeatStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByMovieIdAndStatus(Long movieId, SeatStatus status);
}
