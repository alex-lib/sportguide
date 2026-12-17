package com.sport.service.services;

import static com.sport.service.entities.enums.jointtraining.ApprovalStatus.PENDING;

import com.sport.service.entities.enums.subscriber.RoleType;
import org.springframework.data.domain.Pageable;

import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.entities.JointTraining;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.entities.enums.jointtraining.ApprovalStatus;
import com.sport.service.exceptions.NotFoundException;
import com.sport.service.mappers.jointtraining.JointTrainingMapper;
import com.sport.service.repositories.JointTrainingRepository;
import com.sport.service.store.notifications.Notification;
import com.sport.service.utils.BeanUtils;
import com.sport.service.web.models.joint_training.CreateJointTrainingRequest;
import com.sport.service.web.models.joint_training.ListJointTrainingResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class JointTrainingService {
    private final JointTrainingRepository jointTrainingRepository;
    private final JointTrainingMapper jointTrainingMapper;
    private final SubscriberService subscriberService;
    private final NotificationCreatorService notificationCreatorService;
    private final TelegramMessageSender sender;
    private final ApplicationEventPublisher events;
    private final LocationProperties locationProperties;

    @Value("${telegram.secondAdminId}")
    private String secondAdminId;

    public ListJointTrainingResponse findAllJointTrainings(String districtStr, String dateStr, List<String> sportTypeRequest, String search, Long userId) {
        return findAllJointTrainings(districtStr, dateStr, sportTypeRequest, search, userId, null);
    }

    @Transactional(readOnly = true)
    public ListJointTrainingResponse findAllJointTrainings(String districtStr, String dateStr, List<String> sportTypeRequest,
                                                           String search, Long userId, Pageable pageable) {
        log.info(
                "findAll JointTrainings | district={}, date={}, sportTypes={}",
                districtStr,
                dateStr,
                sportTypeRequest);
        District district;
        if (districtStr == null || districtStr.isEmpty() || districtStr.equals("ALL_DISTRICTS")) {
            district = null;
        } else {
            district = District.valueOf(districtStr);
        }
        LocalDate date = dateStr != null && !dateStr.isEmpty() ? LocalDate.parse(dateStr) : null;
        List<SportType> sportTypes = null;
        if (sportTypeRequest != null && !sportTypeRequest.isEmpty()) {
            sportTypes =
                    sportTypeRequest.stream().map(SportType::valueOf).collect(Collectors.toList());
        }

        if (pageable != null) {
            var now = LocalDateTime.now(ZoneId.of(locationProperties.timeZone()));
            var page = jointTrainingRepository.findWithFilters(district, date, sportTypes, search, pageable, now);
            var response = jointTrainingMapper.jointTrainingListToListJointTrainingResponse(page.getContent(), subscriberService.findById(userId));
            response.setPagination(page);
            return response;
        }
        var result = jointTrainingRepository.findWithFilters(district, date, sportTypes, search);
        log.info(
                "findAll JointTrainings | resolved district={}, date={}, sportTypes={}, search={} | found={} trainings",
                district,
                date,
                sportTypes,
                search,
                result.size());
        return jointTrainingMapper.jointTrainingListToListJointTrainingResponse(result, subscriberService.findById(userId));
    }

    @Transactional
    public boolean createJointTraining(CreateJointTrainingRequest request, Long userId) {
        Subscriber subscriber = subscriberService.findById(userId);
        JointTraining jointTraining =
                jointTrainingMapper.createJointTrainingRequestToJointTraining(request, subscriber);

        jointTraining.setApprovalStatus(PENDING);
        jointTraining = jointTrainingRepository.save(jointTraining);
        jointTraining.setSubscriber(subscriber);

        moderate(jointTraining, subscriber);
        return jointTraining.getApprovalStatus() == PENDING;
    }

    @Transactional
    public boolean updateJointTrainingById(CreateJointTrainingRequest request, Long id, Long userId) {
        Subscriber subscriber = subscriberService.findById(userId);

        JointTraining jointTraining =
                jointTrainingRepository
                        .findById(id)
                        .orElseThrow(() -> new NotFoundException("JointTraining with id " + id + " not found"));

        if (!jointTraining.canBeManagedBy(subscriber)) {
            throw new AccessDeniedException("You don't have permission to update this joint training");
        }

        JointTraining updatedJointTraining =
                jointTrainingMapper.createJointTrainingRequestToJointTraining(request, jointTraining.getSubscriber());

        BeanUtils.copyNonNullProperties(updatedJointTraining, jointTraining);

        jointTraining.setApprovalStatus(ApprovalStatus.PENDING);
        jointTrainingRepository.save(jointTraining);

        moderate(jointTraining, subscriber);
        return jointTraining.getApprovalStatus() == PENDING;
    }

    @Transactional
    public void deleteJointTrainingById(Long id, Long userId) {
        Subscriber subscriber = subscriberService.findById(userId);

        JointTraining jointTraining =
                jointTrainingRepository
                        .findById(id)
                        .orElseThrow(() -> new NotFoundException("JointTraining with id " + id + " not found"));

        if (!jointTraining.canBeManagedBy(subscriber)) {
            throw new AccessDeniedException("You don't have permission to delete this joint training");
        }

        jointTrainingRepository.deleteById(id);
    }

    private void moderate(JointTraining training, Subscriber actor) {
        if (actor.getRole() == RoleType.ADMIN) {
            publish(training);
        } else {
            processJointTrainingApprovalRequest(training);
        }
    }

    @Transactional
    public void approveJointTraining(Long id) {
        JointTraining jt = jointTrainingRepository.findById(id).orElseThrow();

        if (jt.getApprovalStatus() != ApprovalStatus.PENDING) return;

        publish(jt);
        notifyUserApproved(jt);
    }

    private void publish(JointTraining jt) {
        boolean firstPublication = jt.getApprovedAt() == null;
        jt.setApprovalStatus(ApprovalStatus.APPROVED);
        jt.setApprovedAt(LocalDateTime.now());
        jointTrainingRepository.save(jt);
        if (firstPublication) {
            events.publishEvent(
                    Notification.builder()
                            .type(Notification.NotificationType.JOINT_TRAINING)
                            .message(notificationCreatorService.createNewJointTrainingNotification(jt))
                            .build());
        }
    }

    @Transactional
    public void rejectJointTraining(Long id, String reason) {
        JointTraining jt = jointTrainingRepository.findById(id).orElseThrow();

        if (jt.getApprovalStatus() != ApprovalStatus.PENDING) return;

        jt.setApprovalStatus(ApprovalStatus.REJECTED);
        jt.setRejectionReason(reason);
        jointTrainingRepository.save(jt);
        notifyUserRejected(jt, reason);
    }

    @Transactional
    @Scheduled(
            cron = "${app.scheduling.joint-training-cleanup-cron}",
            zone = "${app.location.time-zone}")
    public void deleteJointTrainingByExpiredDate() {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of(locationProperties.timeZone()));
        jointTrainingRepository.deleteByDateAndTimeBefore(now.toLocalDate(), now.toLocalTime());
    }

    private void processJointTrainingApprovalRequest(JointTraining jointTraining) {
        String requestToApprove = notificationCreatorService.createRequestToApproveJointTraining(jointTraining);
        InlineKeyboardMarkup markup = createKeyboardToChooseApprovingOptions(jointTraining.getId());

        SendMessage sendMessage =
                SendMessage.builder()
                        .chatId(secondAdminId)
                        .text(requestToApprove)
                        .replyMarkup(markup)
                        .build();

        sender.sendMessageWithoutPhoto(sendMessage);
        sender.sendMessageWithoutPhoto(
                jointTraining.getSubscriber().getId(),
                "Ваш запрос на создание/обновление совместной тренировки отправлен на проверку админу");
    }

    private InlineKeyboardMarkup createKeyboardToChooseApprovingOptions(Long jointTrainingId) {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        InlineKeyboardButton approve = new InlineKeyboardButton();
        approve.setText("✔️ Одобрить");
        approve.setCallbackData("APPROVE_JT:" + jointTrainingId);
        InlineKeyboardButton reject = new InlineKeyboardButton();
        reject.setText("❌ Отклонить");
        reject.setCallbackData("REJECT_JT:" + jointTrainingId);
        rows.add(List.of(approve, reject));
        markup.setKeyboard(rows);
        return markup;
    }

    private void notifyUserApproved(JointTraining jt) {
        sender.sendMessageWithoutPhoto(
                jt.getSubscriber().getId(),
                notificationCreatorService.createJointTrainingApprovedNotification(jt));
    }

    private void notifyUserRejected(JointTraining jt, String reason) {
        sender.sendMessageWithoutPhoto(
                jt.getSubscriber().getId(),
                notificationCreatorService.createJointTrainingRejectedNotification(reason));
    }
}
