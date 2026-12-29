package com.aquasentinel.servicepiecesrechange.service;

import com.aquasentinel.servicepiecesrechange.messaging.MessagingConstants;
import com.aquasentinel.servicepiecesrechange.messaging.PartRestockedEvent;
import com.aquasentinel.servicepiecesrechange.model.SparePart;
import com.aquasentinel.servicepiecesrechange.repository.PartCategoryRepository;
import com.aquasentinel.servicepiecesrechange.repository.ReservationRepository;
import com.aquasentinel.servicepiecesrechange.repository.SparePartRepository;
import com.aquasentinel.servicepiecesrechange.repository.StockMovementRepository;
import com.aquasentinel.servicepiecesrechange.repository.SupplierRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SparePartServiceRestockEventTest {

    @Mock private SparePartRepository partRepo;
    @Mock private PartCategoryRepository categoryRepo;
    @Mock private SupplierRepository supplierRepo;
    @Mock private ReservationRepository reservationRepo;
    @Mock private StockMovementRepository movementRepo;
    @Mock private RabbitTemplate rabbitTemplate;

    private SparePartService service;

    @BeforeEach
    void setUp() {
        service = new SparePartService(
                partRepo, categoryRepo, supplierRepo, reservationRepo, movementRepo, Optional.of(rabbitTemplate));
        ReflectionTestUtils.setField(service, "messagingEnabled", true);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private SparePart samplePart(int stock, int reserved) {
        return SparePart.builder()
                .id(1L)
                .reference("PIPE-20")
                .name("Tuyau PVC 20mm")
                .quantityInStock(stock)
                .reservedQuantity(reserved)
                .minThreshold(2)
                .maxCapacity(50)
                .unitPrice(new BigDecimal("10.00"))
                .build();
    }

    @Test
    void adjustStockPositivePublishesPartRestockedWithoutTypeIdHeader() {
        SparePart part = samplePart(5, 3);
        when(partRepo.findById(1L)).thenReturn(Optional.of(part));
        when(partRepo.save(any(SparePart.class))).thenAnswer(inv -> inv.getArgument(0));

        service.adjustStock(1L, 10, "RESTOCK-1");

        ArgumentCaptor<PartRestockedEvent> eventCaptor = ArgumentCaptor.forClass(PartRestockedEvent.class);
        ArgumentCaptor<MessagePostProcessor> processorCaptor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate).convertAndSend(
                eq(MessagingConstants.EXCHANGE),
                eq("part.restocked"),
                eventCaptor.capture(),
                processorCaptor.capture()
        );

        PartRestockedEvent event = eventCaptor.getValue();
        assertThat(event.eventId()).isNotNull();
        assertThat(event.partReference()).isEqualTo("PIPE-20");
        assertThat(event.availableQuantity()).isEqualTo(12); // (5 + 10) - 3 reserved

        MessageProperties props = new MessageProperties();
        props.setHeader("__TypeId__", PartRestockedEvent.class.getName());
        Message processed = processorCaptor.getValue().postProcessMessage(new Message(new byte[0], props));
        assertThat(processed.getMessageProperties().getHeaders()).doesNotContainKey("__TypeId__");
    }

    @Test
    void adjustStockNegativeDoesNotPublishPartRestocked() {
        SparePart part = samplePart(10, 2);
        when(partRepo.findById(1L)).thenReturn(Optional.of(part));
        when(partRepo.save(any(SparePart.class))).thenAnswer(inv -> inv.getArgument(0));

        service.adjustStock(1L, -3, "EXIT-1");

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void adjustStockPositivePublishesOnlyAfterTransactionCommit() {
        SparePart part = samplePart(2, 0);
        when(partRepo.findById(1L)).thenReturn(Optional.of(part));
        when(partRepo.save(any(SparePart.class))).thenAnswer(inv -> inv.getArgument(0));

        TransactionSynchronizationManager.initSynchronization();
        service.adjustStock(1L, 4, "RESTOCK-TX");

        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class), any(MessagePostProcessor.class));

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }

        verify(rabbitTemplate).convertAndSend(
                eq(MessagingConstants.EXCHANGE),
                eq("part.restocked"),
                any(PartRestockedEvent.class),
                any(MessagePostProcessor.class)
        );
    }

    @Test
    void updateIncreasingStockPublishesPartRestocked() {
        SparePart existing = samplePart(3, 1);
        when(partRepo.findById(1L)).thenReturn(Optional.of(existing));
        when(partRepo.save(any(SparePart.class))).thenAnswer(inv -> inv.getArgument(0));

        service.update(1L, new SparePartService.SparePartInput(
                "PIPE-20", "Tuyau PVC 20mm", null, "pièce",
                9, 2, 50, new BigDecimal("10.00"), "A1", null, null
        ));

        ArgumentCaptor<PartRestockedEvent> eventCaptor = ArgumentCaptor.forClass(PartRestockedEvent.class);
        verify(rabbitTemplate).convertAndSend(
                eq(MessagingConstants.EXCHANGE),
                eq("part.restocked"),
                eventCaptor.capture(),
                any(MessagePostProcessor.class)
        );
        assertThat(eventCaptor.getValue().availableQuantity()).isEqualTo(8); // 9 - 1 reserved
    }

    @Test
    void updateWithoutStockIncreaseDoesNotPublishPartRestocked() {
        SparePart existing = samplePart(9, 1);
        when(partRepo.findById(1L)).thenReturn(Optional.of(existing));
        when(partRepo.save(any(SparePart.class))).thenAnswer(inv -> inv.getArgument(0));

        service.update(1L, new SparePartService.SparePartInput(
                "PIPE-20", "Tuyau PVC 20mm", "Updated desc", "pièce",
                9, 2, 50, new BigDecimal("12.00"), "A1", null, null
        ));

        verifyNoInteractions(rabbitTemplate);
    }
}
