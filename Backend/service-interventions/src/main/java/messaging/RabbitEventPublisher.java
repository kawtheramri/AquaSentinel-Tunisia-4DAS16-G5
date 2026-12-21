package messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class RabbitEventPublisher {
    private final RabbitTemplate rabbitTemplate;
    public RabbitEventPublisher(RabbitTemplate rabbitTemplate) { this.rabbitTemplate=rabbitTemplate; }
    public void publish(String routingKey, Object event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { rabbitTemplate.convertAndSend(RabbitMqConfig.EXCHANGE, routingKey, event); }
            });
        } else rabbitTemplate.convertAndSend(RabbitMqConfig.EXCHANGE, routingKey, event);
    }
}
