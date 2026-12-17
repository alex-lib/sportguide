package com.sport.service.repositories;

import com.sport.service.entities.JointTraining;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.entities.enums.jointtraining.ApprovalStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Repository
public interface JointTrainingRepository extends JpaRepository<JointTraining, Long>, JpaSpecificationExecutor<JointTraining> {

    @Modifying
    @Query("""
        DELETE FROM JointTraining jt
        WHERE jt.date < :nowDate
            OR (jt.date = :nowDate
                AND jt.time IS NOT NULL
                AND jt.time < :nowTime)
    """)
    void deleteByDateAndTimeBefore(@Param("nowDate") LocalDate currentDate, @Param("nowTime") LocalTime currentTime);

    default List<JointTraining> findWithFilters(District district, LocalDate date, List<SportType> sportTypes, String search) {
        return findWithFilters(district, date, sportTypes, search, Pageable.unpaged(Sort.by("date", "time", "id")), null).getContent();
    }

    default Page<JointTraining> findWithFilters(District district, LocalDate date, List<SportType> sportTypes,
                                               String search, Pageable pageable, java.time.LocalDateTime now) {
        return findAll((root, query, cb) -> {
            List<Predicate> filters = new ArrayList<>();
            filters.add(cb.equal(root.get("approvalStatus"), ApprovalStatus.APPROVED));
            if (now != null) {
                filters.add(cb.or(cb.greaterThan(root.get("date"), now.toLocalDate()),
                        cb.and(cb.equal(root.get("date"), now.toLocalDate()),
                                cb.or(cb.isNull(root.get("time")), cb.greaterThanOrEqualTo(root.get("time"), now.toLocalTime())))));
            }
            if (district != null) filters.add(cb.equal(root.get("district"), district));
            if (date != null) filters.add(cb.equal(root.get("date"), date));
            if (sportTypes != null && !sportTypes.isEmpty()) filters.add(root.get("sportType").in(sportTypes));
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.strip().toLowerCase(Locale.ROOT) + "%";
                filters.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern),
                        cb.like(cb.lower(root.get("placeName")), pattern),
                        cb.like(cb.lower(root.get("address")), pattern),
                        cb.like(cb.lower(root.get("creatorName")), pattern)));
            }
            return cb.and(filters.toArray(Predicate[]::new));
        }, pageable);
    }
}
