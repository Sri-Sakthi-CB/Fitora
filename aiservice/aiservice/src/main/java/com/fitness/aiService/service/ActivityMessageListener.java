package com.fitness.aiService.service;

import com.fitness.aiService.model.Activity;
import com.fitness.aiService.repository.RecommendationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class ActivityMessageListener {

    private final ActivityAIService aiService;
    private final RecommendationRepository recommendationRepository;

    @RabbitListener(queues = "${rabbitmq.queue.name}")
    public void processActivity(Activity activity)
    {
        log.info("Received activity for processing : {}", activity.getId());
        try {
            recommendationRepository.save(aiService.generateRecommendation(activity));
            log.info("Saved recommendation for activity {}", activity.getId());
        } catch (Exception e) {
            // Swallow so RabbitMQ does not endlessly redeliver a message that keeps failing.
            log.error("Failed to generate/save recommendation for activity {}: {}", activity.getId(), e.getMessage());
        }
    }
}
