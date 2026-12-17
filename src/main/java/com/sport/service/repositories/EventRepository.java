package com.sport.service.repositories;

import com.sport.service.entities.Event;
import com.sport.service.entities.enums.common.District;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Repository
public interface EventRepository extends JpaRepository<Event, Long> {

    boolean existsByName(String name);

    boolean existsByNameIgnoreCaseAndDateAndTimeAndPlaceNameIgnoreCase(
            String name, LocalDate date, LocalTime time, String placeName);

    List<Event> findAllByName(String name);

    @Query(
            """
            select e from Event e
            where e.date > :today
               or (e.date = :today and (e.time is null or e.time >= :now))
            order by e.date, e.time nulls last, e.id
            """)
    List<Event> findUpcoming(
            @Param("today") LocalDate today, @Param("now") LocalTime now, Pageable pageable);

    @Modifying
    void deleteByDateAndTimeBefore(LocalDate date, LocalTime time);

    @Query("""
            SELECT e FROM Event e
            WHERE (cast(:district as string) IS NULL OR e.district = :district)
              AND (cast(:date as date) IS NULL OR e.date = :date)
              AND (cast(:today as date) IS NULL OR e.date > :today OR (e.date = :today AND (e.time IS NULL OR e.time >= :now)))
              AND (cast(:search as string) IS NULL
                   OR lower(e.name) LIKE lower(concat('%', cast(:search as string), '%'))
                   OR lower(e.description) LIKE lower(concat('%', cast(:search as string), '%'))
                   OR lower(e.placeName) LIKE lower(concat('%', cast(:search as string), '%'))
                   OR lower(e.address) LIKE lower(concat('%', cast(:search as string), '%')))
            ORDER BY e.date, e.time nulls last, e.id
            """)
    Page<Event> findWithFilters(@Param("district") District district, @Param("date") LocalDate date,
                                @Param("search") String search, @Param("today") LocalDate today,
                                @Param("now") LocalTime now, Pageable pageable);
}
