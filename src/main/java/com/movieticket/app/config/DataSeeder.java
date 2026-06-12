package com.movieticket.app.config;

import com.movieticket.app.entity.Customer;
import com.movieticket.app.entity.Movie;
import com.movieticket.app.entity.Seat;
import com.movieticket.app.entity.SeatStatus;
import com.movieticket.app.repository.CustomerRepository;
import com.movieticket.app.repository.MovieRepository;
import com.movieticket.app.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// Seeds a couple of movies, seats and customers on first run so the API
// is ready to call straight away (see README for sample requests).
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final MovieRepository movieRepository;
    private final SeatRepository seatRepository;
    private final CustomerRepository customerRepository;

    @Override
    public void run(String... args) {
        if (movieRepository.count() > 0) {
            return;
        }

        Movie inception = movieRepository.save(Movie.builder()
                .title("Inception")
                .genre("Sci-Fi")
                .language("English")
                .durationInMinutes(148)
                .theatre("PVR Cinemas - Screen 1")
                .showTime(LocalDateTime.now().plusHours(3))
                .ticketPrice(BigDecimal.valueOf(250))
                .build());

        Movie interstellar = movieRepository.save(Movie.builder()
                .title("Interstellar")
                .genre("Sci-Fi")
                .language("English")
                .durationInMinutes(169)
                .theatre("INOX - Screen 2")
                .showTime(LocalDateTime.now().plusHours(5))
                .ticketPrice(BigDecimal.valueOf(300))
                .build());

        seedSeats(inception, 5);
        seedSeats(interstellar, 5);

        customerRepository.save(Customer.builder()
                .name("Sandesh Kandalkar")
                .email("sandeshkandalkar38@gmail.com")
                .phone("9999999999")
                .build());

        customerRepository.save(Customer.builder()
                .name("Test User")
                .email("test.user@example.com")
                .phone("8888888888")
                .build());
    }

    private void seedSeats(Movie movie, int count) {
        for (int i = 1; i <= count; i++) {
            seatRepository.save(Seat.builder()
                    .seatNumber("A" + i)
                    .status(SeatStatus.AVAILABLE)
                    .movie(movie)
                    .build());
        }
    }
}
