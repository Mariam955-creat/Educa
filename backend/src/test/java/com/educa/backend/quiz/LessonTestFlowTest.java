package com.educa.backend.quiz;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.user.Role;
import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/**
 * Test de leçon (version allégée de la structure des cours) : compté dans la part « contrôles » de la note,
 * et à réussir (seuil du test) pour débloquer l'examen final.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LessonTestFlowTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    void le_test_de_lecon_compte_dans_la_note_et_doit_etre_reussi_pour_l_examen() throws Exception {
        String prof = instructorToken("lt-prof1@example.com");
        long courseId = createCourse(prof, "Cours test de leçon");
        long chapterId = createChapter(prof, courseId, "Chapitre 1", 1);
        long lessonId = createTextContent(prof, chapterId, "Leçon 1", 1);

        long controlId = postId(prof, "/api/v1/chapters/" + chapterId + "/control-quiz", "{\"title\":\"Contrôle\"}");
        long controlQ = questionId(prof, controlId, QUESTION);
        long testId = postId(prof, "/api/v1/contents/" + lessonId + "/lesson-test",
                "{\"title\":\"Test de la leçon 1\",\"passThreshold\":60}");
        long testQ = questionId(prof, testId, QUESTION);
        long examId = postId(prof, "/api/v1/courses/" + courseId + "/final-exam", "{\"title\":\"Examen\"}");
        questionId(prof, examId, QUESTION);

        // un seul test par leçon
        mvc.perform(post("/api/v1/contents/" + lessonId + "/lesson-test").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"Doublon\"}"))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/v1/courses/" + courseId + "/publish").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk());
        String eleve = enrolledLearner("lt-eleve1@example.com", courseId);

        mvc.perform(get("/api/v1/courses/" + courseId + "/quizzes").header("Authorization", "Bearer " + eleve))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.controls.length()").value(1))
                .andExpect(jsonPath("$.lessonTests[0].quizId").value((int) testId))
                .andExpect(jsonPath("$.lessonTests[0].contentId").value((int) lessonId))
                .andExpect(jsonPath("$.lessonTests[0].type").value("LESSON_TEST"))
                .andExpect(jsonPath("$.lessonTests[0].passThreshold").value(60));

        mvc.perform(post("/api/v1/contents/" + lessonId + "/complete").header("Authorization", "Bearer " + eleve))
                .andExpect(status().isOk());
        long controlOk = correctOptionId(prof, controlId);
        long testOk = correctOptionId(prof, testId);
        mvc.perform(post("/api/v1/quizzes/" + controlId + "/attempts").header("Authorization", "Bearer " + eleve)
                        .contentType(APPLICATION_JSON).content(answerBody(controlQ, controlOk)))
                .andExpect(status().isCreated());
        // test de leçon raté : tenté mais pas réussi → examen toujours verrouillé
        mvc.perform(post("/api/v1/quizzes/" + testId + "/attempts").header("Authorization", "Bearer " + eleve)
                        .contentType(APPLICATION_JSON).content("{\"answers\":[{\"questionId\":" + testQ
                                + ",\"selectedOptionIds\":[]}]}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/courses/" + courseId + "/grade").header("Authorization", "Bearer " + eleve))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalExamUnlocked").value(false))
                .andExpect(jsonPath("$.controls.length()").value(2))
                .andExpect(jsonPath("$.controls[1].type").value("LESSON_TEST"))
                .andExpect(jsonPath("$.controls[1].passed").value(false))
                .andExpect(jsonPath("$.controlsAverage").value(50.0));
        mvc.perform(get("/api/v1/quizzes/" + examId).header("Authorization", "Bearer " + eleve))
                .andExpect(status().isForbidden());

        // test réussi : la moyenne des tests intermédiaires monte et l'examen se débloque
        mvc.perform(post("/api/v1/quizzes/" + testId + "/attempts").header("Authorization", "Bearer " + eleve)
                        .contentType(APPLICATION_JSON).content(answerBody(testQ, testOk)))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/courses/" + courseId + "/grade").header("Authorization", "Bearer " + eleve))
                .andExpect(jsonPath("$.finalExamUnlocked").value(true))
                .andExpect(jsonPath("$.controls[1].passed").value(true))
                .andExpect(jsonPath("$.controlsAverage").value(100.0));
    }

    @Test
    void un_controle_rate_dont_les_tentatives_sont_epuisees_ne_bloque_pas_l_examen() throws Exception {
        String prof = instructorToken("lt-prof2@example.com");
        long courseId = createCourse(prof, "Cours tentatives épuisées");
        long chapterId = createChapter(prof, courseId, "Chapitre 1", 1);
        long lessonId = createTextContent(prof, chapterId, "Leçon 1", 1);
        long controlId = postId(prof, "/api/v1/chapters/" + chapterId + "/control-quiz",
                "{\"title\":\"Contrôle\",\"maxAttempts\":1}");
        long controlQ = questionId(prof, controlId, QUESTION);
        long examId = postId(prof, "/api/v1/courses/" + courseId + "/final-exam", "{\"title\":\"Examen\"}");
        questionId(prof, examId, QUESTION);
        mvc.perform(post("/api/v1/courses/" + courseId + "/publish").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk());
        String eleve = enrolledLearner("lt-eleve2@example.com", courseId);

        mvc.perform(post("/api/v1/contents/" + lessonId + "/complete").header("Authorization", "Bearer " + eleve))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/quizzes/" + controlId + "/attempts").header("Authorization", "Bearer " + eleve)
                        .contentType(APPLICATION_JSON).content("{\"answers\":[{\"questionId\":" + controlQ
                                + ",\"selectedOptionIds\":[]}]}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/courses/" + courseId + "/grade").header("Authorization", "Bearer " + eleve))
                .andExpect(jsonPath("$.controls[0].passed").value(true))
                .andExpect(jsonPath("$.controlsAverage").value(0.0))
                .andExpect(jsonPath("$.finalExamUnlocked").value(true));
    }

    private static final String QUESTION = "{\"statement\":\"2+2 ?\",\"type\":\"SINGLE_CHOICE\",\"position\":1,"
            + "\"options\":[{\"label\":\"4\",\"correct\":true,\"position\":1},"
            + "{\"label\":\"5\",\"correct\":false,\"position\":2}]}";

    // ---------- helpers (repris de QuizFlowTest) ----------

    private long correctOptionId(String profToken, long quizId) throws Exception {
        String body = mvc.perform(get("/api/v1/quizzes/" + quizId).header("Authorization", "Bearer " + profToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        java.util.List<Integer> ids = JsonPath.read(body, "$.questions[0].options[?(@.correct == true)].id");
        return ids.get(0).longValue();
    }

    private static String answerBody(long questionId, long optionId) {
        return "{\"answers\":[{\"questionId\":" + questionId + ",\"selectedOptionIds\":[" + optionId + "]}]}";
    }

    private long postId(String token, String url, String json) throws Exception {
        String body = mvc.perform(post(url).header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long questionId(String token, long quizId, String questionJson) throws Exception {
        String body = mvc.perform(post("/api/v1/quizzes/" + quizId + "/questions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON).content(questionJson))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        java.util.List<Integer> ids = JsonPath.read(body, "$.questions[*].id");
        return ids.get(ids.size() - 1).longValue();
    }

    private long createCourse(String token, String title) throws Exception {
        return postId(token, "/api/v1/courses", "{\"title\":\"" + title + "\",\"language\":\"fr\"}");
    }

    private long createChapter(String token, long courseId, String title, int position) throws Exception {
        return postId(token, "/api/v1/courses/" + courseId + "/chapters",
                "{\"title\":\"" + title + "\",\"position\":" + position + "}");
    }

    private long createTextContent(String token, long chapterId, String title, int position) throws Exception {
        return postId(token, "/api/v1/chapters/" + chapterId + "/contents",
                "{\"type\":\"TEXT\",\"title\":\"" + title + "\",\"position\":" + position + ",\"textBody\":\"x\"}");
    }

    private String enrolledLearner(String email, long courseId) throws Exception {
        String token = learnerToken(email);
        mvc.perform(post("/api/v1/courses/" + courseId + "/enroll").header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());
        return token;
    }

    private String learnerToken(String email) throws Exception {
        register(email);
        return login(email);
    }

    private String instructorToken(String email) throws Exception {
        register(email);
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        Role instructor = roleRepository.findByName(RoleName.INSTRUCTOR).orElseThrow();
        user.getRoles().add(instructor);
        userRepository.save(user);
        return login(email);
    }

    private void register(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test\"}"))
                .andExpect(status().isCreated());
    }

    private String login(String email) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.accessToken");
    }
}
