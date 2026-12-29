package messaging;

import event.InterventionCompleted;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import static org.mockito.Mockito.*;

class RabbitEventPublisherTest {
    private final RabbitTemplate rabbit=new RabbitTemplate() {
        @Override public void convertAndSend(String exchange,String routingKey,Object message) { RabbitEventPublisherTest.this.sent(exchange,routingKey,message,null); }
        @Override public void convertAndSend(String exchange,String routingKey,Object message,MessagePostProcessor processor) { RabbitEventPublisherTest.this.sent(exchange,routingKey,message,processor); }
    };
    private final RabbitEventPublisher publisher=new RabbitEventPublisher(rabbit);
    private String exchange; private String routing; private Object payload; private MessagePostProcessor postProcessor;
    private void sent(String e,String r,Object p,MessagePostProcessor pp) { exchange=e; routing=r; payload=p; postProcessor=pp; }
    @AfterEach void cleanSynchronization() { if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization(); }

    @Test void sendsImmediatelyWithoutTransaction() {
        InterventionCompleted e=new InterventionCompleted(UUID.randomUUID(),1L,"L1",2L,"SUCCESS",List.of(),LocalDateTime.now());
        publisher.publish("intervention.completed",e);
        org.assertj.core.api.Assertions.assertThat(exchange).isEqualTo("aquasentinel.events");
        org.assertj.core.api.Assertions.assertThat(routing).isEqualTo("intervention.completed");
        org.assertj.core.api.Assertions.assertThat(payload).isSameAs(e);
    }

    @Test void defersSendUntilAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        InterventionCompleted e=new InterventionCompleted(UUID.randomUUID(),1L,"L1",2L,"SUCCESS",List.of(),LocalDateTime.now());
        publisher.publish("intervention.completed",e);
        org.assertj.core.api.Assertions.assertThat(payload).isNull();
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) synchronization.afterCommit();
        org.assertj.core.api.Assertions.assertThat(payload).isSameAs(e);
        org.assertj.core.api.Assertions.assertThat(routing).isEqualTo("intervention.completed");
    }

    @Test void publishWithoutTypeIdRemovesTypeIdHeaderAndDefersUntilAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        event.MaintenanceStatusChanged e=new event.MaintenanceStatusChanged(
                UUID.randomUUID().toString(),22L,"ASSIGNED","CANCELLED",LocalDateTime.now(),List.of());
        publisher.publishWithoutTypeId(RabbitMqConfig.MAINTENANCE_STATUS_CHANGED_ROUTING_KEY,e);
        org.assertj.core.api.Assertions.assertThat(payload).isNull();
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) synchronization.afterCommit();
        org.assertj.core.api.Assertions.assertThat(exchange).isEqualTo("aquasentinel.events");
        org.assertj.core.api.Assertions.assertThat(routing).isEqualTo("maintenance.status.changed");
        org.assertj.core.api.Assertions.assertThat(payload).isSameAs(e);
        MessageProperties props=new MessageProperties();
        props.setHeader("__TypeId__","event.MaintenanceStatusChanged");
        Message processed=postProcessor.postProcessMessage(new Message(new byte[0],props));
        org.assertj.core.api.Assertions.assertThat(processed.getMessageProperties().getHeaders()).doesNotContainKey("__TypeId__");
    }
}
