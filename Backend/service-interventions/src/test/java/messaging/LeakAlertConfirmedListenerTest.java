package messaging;

import entity.EventReceipt;
import event.LeakAlertConfirmed;
import exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import repository.EventReceiptRepository;
import service.MaintenanceWorkflowService;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeakAlertConfirmedListenerTest {
    @Mock EventReceiptRepository receipts;
    @Mock MaintenanceWorkflowService workflow;
    LeakAlertConfirmedListener listener;
    @BeforeEach void setUp() { listener=new LeakAlertConfirmedListener(receipts,workflow); }
    private LeakAlertConfirmed event() { return new LeakAlertConfirmed(UUID.randomUUID(),"LEAK-7",7L,"HIGH",4.2); }

    @Test void confirmedAlertDelegatesCreationToSharedWorkflowAndRecordsReceipt() {
        LeakAlertConfirmed e=event(); when(receipts.existsByEventIdAndConsumer(e.eventId().toString(),"leak-alert-confirmed")).thenReturn(false);
        when(workflow.fromConfirmedEvent(e)).thenReturn(Optional.empty());
        listener.consume(e);
        verify(workflow).fromConfirmedEvent(e);
        ArgumentCaptor<EventReceipt> receipt=ArgumentCaptor.forClass(EventReceipt.class); verify(receipts).save(receipt.capture());
        assertThat(receipt.getValue()).isNotNull();
    }

    @Test void duplicateEventIdIsAcknowledgedWithoutCallingWorkflow() {
        LeakAlertConfirmed e=event(); when(receipts.existsByEventIdAndConsumer(e.eventId().toString(),"leak-alert-confirmed")).thenReturn(true);
        listener.consume(e);
        verifyNoInteractions(workflow); verify(receipts,never()).save(any());
    }

    @Test void alreadyActiveLeakIsIgnoredByWorkflowAndMessageIsMarkedProcessed() {
        LeakAlertConfirmed e=event(); when(receipts.existsByEventIdAndConsumer(e.eventId().toString(),"leak-alert-confirmed")).thenReturn(false);
        when(workflow.fromConfirmedEvent(e)).thenReturn(Optional.empty());
        listener.consume(e);
        verify(workflow).fromConfirmedEvent(e); verify(receipts).save(any(EventReceipt.class));
    }

    @Test void businessRejectionIsAcknowledgedAndRecordedWithoutRetry() {
        LeakAlertConfirmed e=event(); when(receipts.existsByEventIdAndConsumer(e.eventId().toString(),"leak-alert-confirmed")).thenReturn(false);
        when(workflow.fromConfirmedEvent(e)).thenThrow(new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY,"not verified"));
        assertThatCode(() -> listener.consume(e)).doesNotThrowAnyException();
        verify(receipts).save(any(EventReceipt.class));
    }

    @Test void technicalFailureIsRethrownSoContainerCanRetry() {
        LeakAlertConfirmed e=event(); when(receipts.existsByEventIdAndConsumer(e.eventId().toString(),"leak-alert-confirmed")).thenReturn(false);
        when(workflow.fromConfirmedEvent(e)).thenThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,"offline"));
        assertThatThrownBy(() -> listener.consume(e)).isInstanceOf(BusinessException.class);
        verify(receipts,never()).save(any());
    }
}
