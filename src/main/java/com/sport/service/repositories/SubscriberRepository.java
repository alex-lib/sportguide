package com.sport.service.repositories;

import com.sport.service.entities.Subscriber;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SubscriberRepository extends JpaRepository<Subscriber, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Subscriber> findLockedById(Long id);

    @Query("select s.id from Subscriber s")
    List<Long> findAllIds();

    long count();

    int countByGetEventsTrue();

    List<Subscriber> findAllByGetEventsTrue();

    List<Subscriber> findAllByGetWeatherTrue();

    List<Subscriber> findAllByGetPlacesTrue();

    List<Subscriber> findAllByGetCoachesTrue();

    List<Subscriber> findAllByGetJointTrainingsTrue();

    List<Subscriber> findAllByUsernameIgnoreCase(String username);
}
