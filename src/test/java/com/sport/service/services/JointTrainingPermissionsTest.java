package com.sport.service.services;

import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.entities.JointTraining;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.entities.enums.subscriber.RoleType;
import com.sport.service.mappers.jointtraining.JointTrainingMapperDelegate;
import com.sport.service.repositories.JointTrainingRepository;
import com.sport.service.web.models.joint_training.CreateJointTrainingRequest;
import com.sport.service.web.models.joint_training.JointTrainingResponse;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.context.ApplicationEventPublisher;
import com.sport.service.entities.enums.jointtraining.ApprovalStatus;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JointTrainingPermissionsTest {
    private final JointTrainingRepository repository = mock(JointTrainingRepository.class);
    private final SubscriberService subscribers = mock(SubscriberService.class);
    private final NotificationCreatorService notifications = mock(NotificationCreatorService.class);
    private final TelegramMessageSender sender = mock(TelegramMessageSender.class);
    private final JointTrainingService service = new JointTrainingService(repository,
            new JointTrainingMapperDelegate() {}, subscribers, notifications,
            sender, mock(ApplicationEventPublisher.class), null);
    private final Subscriber author = Subscriber.builder().id(10L).username("runner").role(RoleType.SUBSCRIBER).build();
    private final Subscriber other = Subscriber.builder().id(11L).role(RoleType.SUBSCRIBER).build();
    private final Subscriber admin = Subscriber.builder().id(12L).role(RoleType.ADMIN).build();

    private JointTraining training(long id, Subscriber owner) {
        return JointTraining.builder().id(id).subscriber(owner).sportType(SportType.RUNNING).district(District.CENTRALNYY).build();
    }

    @Test
    void listPermissionsAreSpecificToTheViewerAndTraining() {
        when(repository.findWithFilters(null, null, null, null)).thenReturn(List.of(training(1, author), training(2, other)));
        when(subscribers.findById(10L)).thenReturn(Subscriber.builder().id(10L).role(RoleType.SUBSCRIBER).build());
        when(subscribers.findById(11L)).thenReturn(other);
        when(subscribers.findById(12L)).thenReturn(admin);

        var first = service.findAllJointTrainings(null, null, null, null, 10L).getList();
        assertThat(first).extracting(JointTrainingResponse::isCanManage).containsExactly(true, false);
        var second = service.findAllJointTrainings(null, null, null, null, 11L).getList();
        assertThat(second).extracting(JointTrainingResponse::isCanManage).containsExactly(false, true);
        assertThat(second.getFirst().getLinkToChatWithCreator()).isEqualTo("https://t.me/runner");
        assertThat(service.findAllJointTrainings(null, null, null, null, 12L).getList())
                .extracting(JointTrainingResponse::isCanManage).containsExactly(true, true);
        assertThat(service.findAllJointTrainings(null, null, null, null, 13L).getList())
                .extracting(JointTrainingResponse::isCanManage).containsExactly(false, false);
    }

    @Test
    void anotherSubscriberCannotUpdateOrDelete() {
        var training = training(1, author);
        when(repository.findById(1L)).thenReturn(Optional.of(training));
        when(subscribers.findById(11L)).thenReturn(other);
        assertThatThrownBy(() -> service.updateJointTrainingById(new CreateJointTrainingRequest(), 1L, 11L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.deleteJointTrainingById(1L, 11L)).isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).save(training);
        verify(repository, never()).deleteById(1L);
    }

    @Test
    void adminEditKeepsOriginalAuthor() {
        var training = training(1, author);
        when(repository.findById(1L)).thenReturn(Optional.of(training));
        when(subscribers.findById(12L)).thenReturn(admin);
        training.setApprovedAt(java.time.LocalDateTime.now());
        var request = new CreateJointTrainingRequest();
        request.setTitle("Пробежка");
        request.setSportType("RUNNING");
        request.setDistrict("CENTRALNYY");
        request.setDate("2027-01-01");
        request.setTime("09:00");
        service.updateJointTrainingById(request, 1L, 12L);
        assertThat(training.getSubscriber()).isSameAs(author);
        assertThat(training.getApprovalStatus()).isEqualTo(ApprovalStatus.APPROVED);
        org.mockito.Mockito.verifyNoInteractions(sender, notifications);
        assertThat(training.getTitle()).isEqualTo("Пробежка");
    }
}
