package com.sport.service.services;

import com.sport.service.configurations.MinioService;
import com.sport.service.dto.CoachDto;
import com.sport.service.entities.Coach;
import com.sport.service.entities.Place;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.coach.Sex;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.exceptions.NotFoundException;
import com.sport.service.mappers.coach.CoachMapper;
import com.sport.service.repositories.CoachRepository;
import com.sport.service.store.notifications.Notification;
import com.sport.service.utils.BeanUtils;
import com.sport.service.web.models.coach.CoachApplication;
import com.sport.service.web.models.coach.CoachRequest;
import com.sport.service.web.models.coach.CoachResponse;
import com.sport.service.web.models.coach.ListCoachResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CoachService {
    private final CoachRepository coachRepository;
    private final SubscriberService subscriberService;
    private final PlaceService placeService;
    private final MinioService minioService;
    private final CoachMapper coachMapper;
    private final ApplicationEventPublisher events;
    private final NotificationCreatorService notificationCreatorService;

    @Transactional(readOnly = true)
    public ListCoachResponse findAllCoaches(
            List<String> sportTypesRequest,
            Integer age,
            String sex,
            Integer yearsOfExperience,
            String search) {
        return findAllCoaches(sportTypesRequest, age, sex, yearsOfExperience, search, false);
    }

    @Transactional(readOnly = true)
    public ListCoachResponse findAllCoaches(
            List<String> sportTypesRequest,
            Integer age,
            String sex,
            Integer yearsOfExperience,
            String search,
            boolean includeHidden) {
        return findAllCoaches(
                sportTypesRequest,
                age,
                sex,
                yearsOfExperience,
                search,
                includeHidden,
                null,
                null,
                null,
                null);
    }

    @Transactional(readOnly = true)
    public ListCoachResponse findAllCoaches(
            List<String> sportTypesRequest,
            Integer age,
            String sex,
            Integer yearsOfExperience,
            String search,
            boolean includeHidden,
            Integer ageFrom,
            Integer ageTo,
            Integer experienceFrom,
            Integer experienceTo) {
        return findAllCoaches(sportTypesRequest, age, sex, yearsOfExperience, search, includeHidden, ageFrom, ageTo,
                experienceFrom, experienceTo, null);
    }

    @Transactional(readOnly = true)
    public ListCoachResponse findAllCoaches(List<String> sportTypesRequest, Integer age, String sex,
            Integer yearsOfExperience, String search, boolean includeHidden, Integer ageFrom, Integer ageTo,
            Integer experienceFrom, Integer experienceTo, Pageable pageable) {
        validateRange(ageFrom, ageTo, 18, 100, "Возраст");
        validateRange(experienceFrom, experienceTo, 0, 80, "Опыт работы");
        List<SportType> sportTypes = null;
        if (sportTypesRequest != null && !sportTypesRequest.isEmpty()) {
            sportTypes =
                    sportTypesRequest.stream().map(SportType::valueOf).collect(Collectors.toList());
        }
        Sex sexEnum = sex != null ? Sex.valueOf(sex) : null;
        if (pageable != null) {
            var page = coachRepository.findPage(sportTypes == null ? null : sportTypes.stream().map(Enum::name).toArray(String[]::new),
                    sexEnum == null ? null : sexEnum.name(), age, yearsOfExperience, search, ageFrom, ageTo, experienceFrom,
                    experienceTo, includeHidden, LocalDate.now(), pageable);
            var response = coachMapper.listCoachToListCoachResponse(page.getContent());
            response.setPagination(page);
            return response;
        }
        var result =
                coachRepository.findWithFilters(
                        sportTypes,
                        sexEnum,
                        age,
                        yearsOfExperience,
                        search,
                        ageFrom,
                        ageTo,
                        experienceFrom,
                        experienceTo);
        if (!includeHidden)
            result =
                    result.stream()
                            .filter(coach -> Boolean.TRUE.equals(coach.getShowInWeb()))
                            .filter(
                                    coach ->
                                            coach.getExpiredDateForSubscriptionToBeCoach() == null
                                                    || !coach.getExpiredDateForSubscriptionToBeCoach()
                                                            .isBefore(LocalDate.now()))
                            .toList();
        return coachMapper.listCoachToListCoachResponse(result);
    }

    private static void validateRange(Integer from, Integer to, int min, int max, String name) {
        if ((from != null && (from < min || from > max))
                || (to != null && (to < min || to > max))
                || (from != null && to != null && from > to)) {
            throw new IllegalArgumentException(name + ": некорректный диапазон");
        }
    }

    @Transactional
    public Long createCoach(CoachRequest request, MultipartFile photo) {
        Coach coach = saveNewCoach(request);

        if (photo != null && !photo.isEmpty()) {
            String filename = photo.getOriginalFilename();
            if (filename == null || !filename.matches("[a-zA-Z0-9_-]+[.][a-zA-Z0-9]+")) filename = "photo.jpg";
            String objectName = "coaches/" + coach.getId() + "/" + filename;
            minioService.uploadFile(objectName, photo);
            coach.setPhotoUrl(minioService.getFileUrl(objectName));
            coachRepository.save(coach);
            log.info(
                    "Photo uploaded to MinIO for new coach '{}' (id={}): {}",
                    request.getName(),
                    coach.getId(),
                    objectName);
        }
        return coach.getId();
    }

    @Transactional
    public void createCoachFromBot(CoachDto dto, byte[] photo) {
        Subscriber subscriber = subscriberService.findById(dto.getSubscriberId());
        if (subscriber == null) {
            throw new IllegalArgumentException("Пользователь тренера не найден");
        }
        List<Place> workPlaces = resolveWorkPlaces(dto.getWorkPlacesNames());
        Coach coach = coachMapper.coachDtoToCoach(dto);
        coach.setSubscriber(subscriber);
        coach.setWorkPlaces(workPlaces);
        LocalDate today = LocalDate.now();
        coach.setCreatedAt(today);
        coach.setExpiredDateForSubscriptionToBeCoach(
                today.plusMonths(dto.getMonthsForSubscriptionToBeCoach()));
        coach = saveAndAnnounce(coach);
        String objectName = "coaches/" + coach.getId() + "/photo.jpg";
        minioService.uploadFileBytes(objectName, photo, "image/jpeg");
        coach.setPhotoUrl(minioService.getFileUrl(objectName));
        coachRepository.save(coach);
    }

    @Transactional(readOnly = true)
    public CoachRequest getForEditing(Long id) {
        return coachMapper.coachToRequest(findCoachById(id));
    }

    private Subscriber resolveSubscriber(CoachRequest request) {
        if (request.getSubscriberId() != null) {
            Subscriber subscriber = subscriberService.findById(request.getSubscriberId());
            if (subscriber == null)
                throw new IllegalArgumentException("Пользователь тренера не найден");
            return subscriber;
        }
        String username = request.getSubscriberUsername();
        if (username == null || username.isBlank())
            throw new IllegalArgumentException("Укажите Telegram пользователя тренера");
        return subscriberService
                .findByUsername(username.replaceFirst("^@", ""))
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        "Пользователь не найден. Тренер должен сначала открыть бота"
                                                + " SportGuide."));
    }

    private Coach saveNewCoach(CoachRequest request) {
        Subscriber subscriber = resolveSubscriber(request);
        List<Place> workPlaces = resolveWorkPlaces(request.getWorkPlacesNames());

        Coach coach = coachMapper.coachRequestToCoach(request, null, subscriber, workPlaces);
        return saveAndAnnounce(coach);
    }

    private List<Place> resolveWorkPlaces(List<String> names) {
        List<Place> workPlaces = new ArrayList<>();
        for (String name : names == null ? List.<String>of() : names) {
            Place place = placeService.findByName(name);
            if (place == null) throw new IllegalArgumentException("Место не найдено: " + name);
            workPlaces.add(place);
        }
        return workPlaces;
    }

    Long publishApplication(Subscriber subscriber, CoachApplication form, List<Place> places, byte[] photo, short months) {
        LocalDate today = LocalDate.now();
        Coach coach = Coach.builder()
                .subscriber(subscriber)
                .name(form.name().strip())
                .sportTypes(form.sportTypes())
                .description(form.description().strip())
                .age(form.age())
                .sex(form.sex())
                .yearsOfExperience(form.yearsOfExperience())
                .education(form.education().strip())
                .phoneNumber(form.phoneNumber())
                .workPlaces(places)
                .otherWorkPlaces(form.otherWorkPlaces())
                .createdAt(today)
                .monthsForSubscriptionToBeCoach(months)
                .expiredDateForSubscriptionToBeCoach(today.plusMonths(months))
                .showInWeb(true)
                .build();
        saveAndAnnounce(coach);
        String key = "coaches/" + coach.getId() + "/photo.jpg";
        minioService.uploadFileBytes(key, photo, "image/jpeg");
        coach.setPhotoUrl(minioService.getFileUrl(key));
        return coach.getId();
    }

    void applyChanges(Coach coach, CoachApplication form, List<Place> places, byte[] replacement) {
        coach.setName(form.name().strip());
        coach.setSportTypes(new ArrayList<>(form.sportTypes()));
        coach.setDescription(form.description().strip());
        coach.setAge(form.age());
        coach.setSex(form.sex());
        coach.setYearsOfExperience(form.yearsOfExperience());
        coach.setEducation(form.education().strip());
        coach.setPhoneNumber(form.phoneNumber());
        coach.setWorkPlaces(new ArrayList<>(places));
        coach.setOtherWorkPlaces(form.otherWorkPlaces());
        if (replacement != null) {
            String key = "coaches/" + coach.getId() + "/" + UUID.randomUUID() + ".jpg";
            minioService.uploadFileBytes(key, replacement, "image/jpeg");
            minioService.deleteFile(coach.getPhotoUrl());
            coach.setPhotoUrl(minioService.getFileUrl(key));
        }
        coachRepository.saveAndFlush(coach);
    }

    private Coach saveAndAnnounce(Coach coach) {
        Coach saved = coachRepository.save(coach);
        if (Boolean.TRUE.equals(saved.getShowInWeb())) {
            events.publishEvent(
                    Notification.builder()
                            .type(Notification.NotificationType.COACH)
                            .message(notificationCreatorService.createNewCoachNotification(saved))
                            .build());
        }
        return saved;
    }

    @Transactional
    @Scheduled(cron = "${app.scheduling.coach-expiration-cron}", zone = "${app.location.time-zone}")
    public void turnOffToShowInWebByExpiredDateForSubscriptionToBeCoach() {
        coachRepository.turnOffToShowInWebByExpiredDateForSubscriptionToBeCoach(LocalDate.now());
    }

    public Coach findCoachById(Long id) {
        return coachRepository
                .findById(id)
                .orElseThrow(() -> new NotFoundException("Coach with id " + id + " was not found"));
    }

    @Transactional(readOnly = true)
    public CoachResponse getProfile(Long id, boolean includeHidden) {
        Coach coach = findCoachById(id);
        if (!includeHidden
                && (!Boolean.TRUE.equals(coach.getShowInWeb())
                        || (coach.getExpiredDateForSubscriptionToBeCoach() != null
                                && coach.getExpiredDateForSubscriptionToBeCoach()
                                        .isBefore(LocalDate.now())))) {
            throw new NotFoundException("Coach with id " + id + " was not found");
        }
        return coachMapper.listCoachToListCoachResponse(List.of(coach)).getList().getFirst();
    }

    @Transactional
    public void deleteCoachById(Long id) {
        deleteCoach(findCoachById(id));
    }

    @Transactional
    public boolean deleteCoachByUsername(String username) {
        Coach coach =
                subscriberService
                        .findByUsername(username)
                        .flatMap(
                                subscriber ->
                                        coachRepository.findBySubscriberId(subscriber.getId()))
                        .orElse(null);
        if (coach == null) return false;
        deleteCoach(coach);
        return true;
    }

    private void deleteCoach(Coach coach) {
        coachRepository.delete(coach);
        coachRepository.flush();
        if (coach.getPhotoUrl() != null) {
            String objectName = coach.getPhotoUrl().replaceFirst("^https?://", "");
            String storagePrefix = minioService.getFileUrl("");
            if (objectName.startsWith(storagePrefix)) {
                objectName = objectName.substring(storagePrefix.length());
            }
            minioService.deleteFile(objectName);
        }
    }

    @Transactional
    public void updateCoachById(Long id, CoachRequest request, MultipartFile photo) {
        Coach coach = findCoachById(id);
        Subscriber subscriber = resolveSubscriber(request);
        List<Place> workPlaces = resolveWorkPlaces(request.getWorkPlacesNames());

        String photoUrl = coach.getPhotoUrl();
        if (photo != null && !photo.isEmpty()) {
            String objectName = "coaches/" + id + "/" + UUID.randomUUID();
            minioService.uploadFile(objectName, photo);
            minioService.deleteFile(photoUrl);
            photoUrl = minioService.getFileUrl(objectName);
            log.info(
                    "Photo updated in MinIO for coach '{}' (id={}): {}",
                    coach.getName(),
                    id,
                    objectName);
        }

        Coach updatedCoach =
                coachMapper.coachRequestToCoach(request, photoUrl, subscriber, workPlaces);
        updatedCoach.setCreatedAt(coach.getCreatedAt());
        if (java.util.Objects.equals(
                coach.getMonthsForSubscriptionToBeCoach(),
                request.getMonthsForSubscriptionToBeCoach())) {
            updatedCoach.setExpiredDateForSubscriptionToBeCoach(
                    coach.getExpiredDateForSubscriptionToBeCoach());
        }
        BeanUtils.copyNonNullProperties(updatedCoach, coach);
        coachRepository.save(coach);
    }

    @Transactional
    public String uploadPhoto(Long id, MultipartFile file) {
        Coach coach = findCoachById(id);
        String objectName = "coaches/" + id + "/" + UUID.randomUUID();
        minioService.uploadFile(objectName, file);
        String url = minioService.getFileUrl(objectName);
        minioService.deleteFile(coach.getPhotoUrl());
        coach.setPhotoUrl(url);
        coachRepository.save(coach);
        log.info("Photo uploaded for coach '{}' (id={}): {}", coach.getName(), id, objectName);
        return url;
    }

    @Transactional
    public void deletePhoto(Long id) {
        Coach coach = findCoachById(id);
        String photoUrl = coach.getPhotoUrl();
        if (photoUrl != null) {
            minioService.deleteFile(photoUrl);
            coach.setPhotoUrl(null);
            log.info("Photo deleted for coach '{}': {}", id, photoUrl);
        }
        coachRepository.save(coach);
    }

    public byte[] getPhoto(String photoUrl) {
        if (photoUrl == null || photoUrl.isEmpty()) {
            log.warn("No photoUrl provided");
            return new byte[0];
        }
        try {
            byte[] photo = minioService.getFile(photoUrl);
            if (photo == null || photo.length == 0) {
                log.warn("No photo found in MinIO for URL: {}", photoUrl);
                return new byte[0];
            }
            return photo;
        } catch (Exception e) {
            log.error("Failed to get photo for URL {}: {}", photoUrl, e.getMessage());
            return new byte[0];
        }
    }
}
