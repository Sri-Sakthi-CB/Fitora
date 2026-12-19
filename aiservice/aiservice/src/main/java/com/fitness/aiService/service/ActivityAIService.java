package com.fitness.aiService.service;

import com.fitness.aiService.model.Activity;
import com.fitness.aiService.model.Recommendation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class ActivityAIService {
    private final GeminiService geminiService;
    private final JsonMapper objectMapper = JsonMapper.builder().build();

    public Recommendation generateRecommendation(Activity activity){
        String prompt = createPromptForActivity(activity);
        String aiResponse = geminiService.getAnswer(prompt);
        log.info("RESPONSE FROM AI: {}", aiResponse);
        return processAiResponse(activity, aiResponse);
    }


    private Recommendation processAiResponse(Activity activity, String aiResponse) {
        try {
            // Gemini wraps the model output: candidates[0].content.parts[0].text
            String text = objectMapper.readTree(aiResponse)
                    .path("candidates").path(0)
                    .path("content").path("parts").path(0)
                    .path("text").asString("");
            text = text.replaceAll("(?s)^\\s*```(?:json)?\\s*", "").replaceAll("(?s)\\s*```\\s*$", "");

            JsonNode rec = objectMapper.readTree(text).path("recommendations");
            JsonNode analysis = rec.path("analysis");

            String overall = String.join("\n",
                    "Overall: " + analysis.path("overall").asString(""),
                    "Pace: " + analysis.path("pace").asString(""),
                    "Heart rate: " + analysis.path("heartRate").asString(""),
                    "Calories: " + analysis.path("caloriesBurned").asString(""));

            List<String> improvements = new ArrayList<>();
            for (JsonNode n : rec.path("improvements")) {
                improvements.add(n.path("area").asString("") + ": " + n.path("recommendation").asString(""));
            }
            List<String> suggestions = new ArrayList<>();
            for (JsonNode n : rec.path("suggestions")) {
                suggestions.add(n.path("workout").asString("") + ": " + n.path("description").asString(""));
            }
            JsonNode plan = rec.path("nextWorkoutPlan");
            String nextPlan = plan.isMissingNode() ? null :
                    "Focus: " + plan.path("focus").asString("")
                            + ", Duration: " + plan.path("duration").asString("")
                            + ", Intensity: " + plan.path("intensity").asString("");

            Recommendation Response = Recommendation.builder()
                    .activityId(activity.getId())
                    .userId(activity.getUserId())
                    .activityType(activity.getType())
                    .recommendation(overall)
                    .improvements(improvements)
                    .suggestions(suggestions)
                    .recovery(toStringList(rec.path("recovery")))
                    .nutrition(toStringList(rec.path("nutrition")))
                    .safety(toStringList(rec.path("safety")))
                    .nextWorkoutPlan(nextPlan)
                    .build();

            log.info("PARSED RESPONSE FROM AI: {}", Response);
            return Response;

        } catch (Exception e) {
            log.error("Failed to parse AI response for activity {}: {}", activity.getId(), e.getMessage());
            return createDefaultRecommendation(activity);
        }
    }

    private List<String> toStringList(JsonNode array) {
        List<String> out = new ArrayList<>();
        for (JsonNode n : array) {
            out.add(n.asString(""));
        }
        return out;
    }

    private Recommendation createDefaultRecommendation(Activity activity) {
        return Recommendation.builder()
                .activityId(activity.getId())
                .userId(activity.getUserId())
                .activityType(activity.getType())
                .recommendation("Unable to generate detailed analysis")
                .improvements(List.of("Continue with your current routine"))
                .suggestions(List.of("Consider consulting a fitness professional"))
                .recovery(List.of("Stay hydrated and get enough rest"))
                .nutrition(List.of("Maintain a balanced diet"))
                .safety(List.of("Warm up before and cool down after exercise"))
                .build();
    }

    private String createPromptForActivity(Activity activity) {
        return String.format("""
                Analyze this fitness activity and provide detailed recommendations in the following Exact JSON format.
                Respond with valid JSON only (no markdown, no trailing commas).

                Activity details:
                - Type: %s
                - Duration (minutes): %s
                - Calories burned: %s
                - Additional metrics: %s

                {
                  "activity": "%s",
                  "recommendations": {
                    "analysis": {
                      "overall": "Overall analysis here",
                      "pace": "Pace analysis here",
                      "heartRate": "Heart rate analysis here",
                      "caloriesBurned": "Calories analysis here"
                    },
                    "improvements": [
                      {
                        "area": "Area name",
                        "recommendation": "Improvement Recommendation here"
                      }
                    ],
                    "suggestions": [
                      {
                        "workout": "Workout description",
                        "description": "Detailed workout suggestion here"
                      }
                    ],
                    "nextWorkoutPlan": {
                      "focus": "Focus of the next session",
                      "duration": "Recommended duration",
                      "intensity": "Recommended intensity"
                    },
                    "recovery": [
                      "Recovery tip 1",
                      "Recovery tip 2"
                    ],
                    "nutrition": [
                      "Nutrition tip 1",
                      "Nutrition tip 2"
                    ],
                    "safety": [
                      "Safety guideline 1",
                      "Safety guideline 2"
                    ]
                  }
                }
                """,
                activity.getType(),
                activity.getDuration(),
                activity.getCaloriesBurned(),
                activity.getAdditionalMetrics(),
                activity.getType());

    }

}
