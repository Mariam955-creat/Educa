package com.educa.backend.translation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/**
 * Traduction automatique des cours : l'original s'affiche d'abord, la traduction arrive en arrière-plan et n'est
 * demandée qu'une fois ; un texte modifié est retraduit ; une traduction du formateur reste prioritaire.
 * Le traducteur est simulé (jamais d'appel DeepL). Sans {@code @Transactional} : la traduction est enregistrée par
 * un autre fil, qui doit voir les données.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MachineTranslationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @MockitoBean
    private MachineTranslator translator;

    private String suffix;

    @BeforeEach
    void setUp() {
        String nano = String.valueOf(System.nanoTime());
        suffix = nano.substring(nano.length() - 8);
        when(translator.enabled()).thenReturn(true);
        when(translator.translate(anyList(), any(), anyString())).thenAnswer(call -> {
            List<String> texts = call.getArgument(0);
            String target = call.getArgument(2);
            return texts.stream().map(text -> "[" + target + "] " + text).toList();
        });
    }

    @Test
    void un_cours_publie_est_traduit_une_fois_puis_retraduit_sil_change() throws Exception {
        String prof = instructor("mt-prof-" + suffix + "@example.com");
        long id = publishedCourse(prof, "Cuisine " + suffix);
        String slug = slug(prof, id);

        // 1re lecture en anglais : l'original, la traduction part en arrière-plan
        mvc.perform(get("/api/v1/courses/" + slug + "?displayLanguage=en"))
                .andExpect(jsonPath("$.title").value("Cuisine " + suffix));
        String translated = waitFor(() -> title(slug, "en"), "[en] Cuisine " + suffix);
        org.assertj.core.api.Assertions.assertThat(translated).isEqualTo("[en] Cuisine " + suffix);
        // La langue d'origine n'est jamais traduite
        mvc.perform(get("/api/v1/courses/" + slug + "?displayLanguage=fr"))
                .andExpect(jsonPath("$.title").value("Cuisine " + suffix));
        // Relue plusieurs fois : traduite une seule fois
        title(slug, "en");
        verify(translator, times(1)).translate(eq(List.of("Cuisine " + suffix)), eq("fr"), eq("en"));

        // Titre modifié : l'ancienne traduction est périmée, l'original s'affiche puis la nouvelle traduction
        mvc.perform(put("/api/v1/courses/" + id).header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Pâtisserie " + suffix + "\",\"language\":\"fr\",\"price\":0}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/courses/" + slug + "?displayLanguage=en"))
                .andExpect(jsonPath("$.title").value("Pâtisserie " + suffix));
        waitFor(() -> title(slug, "en"), "[en] Pâtisserie " + suffix);

        // Une traduction saisie par le formateur l'emporte
        mvc.perform(put("/api/v1/courses/" + id + "/translations/en").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"courseTitle\":\"Baking by hand\",\"chapters\":[]}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/courses/" + slug + "?displayLanguage=en"))
                .andExpect(jsonPath("$.title").value("Baking by hand"));
    }

    @Test
    void profil_du_formateur_traduit_langue_detectee_par_deepl() throws Exception {
        String email = "mt-prof3-" + suffix + "@example.com";
        String prof = instructor(email);
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        user.setHeadline("Formatrice en anglais " + suffix);
        user.setBio("Douze ans d'expérience " + suffix);
        userRepository.save(user);
        long id = publishedCourse(prof, "Anglais " + suffix);
        String slug = slug(prof, id);

        waitFor(() -> JsonPath.read(mvc.perform(get("/api/v1/courses/" + slug + "?displayLanguage=en"))
                .andReturn().getResponse().getContentAsString(), "$.instructorBio"),
                "[en] Douze ans d'expérience " + suffix);
        // Langue d'origine inconnue : DeepL la détecte (pas de source_lang)
        verify(translator).translate(eq(List.of("Formatrice en anglais " + suffix, "Douze ans d'expérience " + suffix)),
                isNull(), eq("en"));
        // Profil public : même traduction
        mvc.perform(get("/api/v1/users/" + user.getId() + "/profile?displayLanguage=en")
                        .header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.headline").value("[en] Formatrice en anglais " + suffix));
    }

    @Test
    void quiz_traduit_pour_lapprenant_original_pour_le_formateur() throws Exception {
        String prof = instructor("mt-prof4-" + suffix + "@example.com");
        String body = mvc.perform(post("/api/v1/courses").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Quiz " + suffix + "\",\"language\":\"fr\",\"price\":0}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long courseId = ((Number) JsonPath.read(body, "$.id")).longValue();
        body = mvc.perform(post("/api/v1/courses/" + courseId + "/chapters").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"Bases\",\"position\":1}"))
                .andReturn().getResponse().getContentAsString();
        long chapterId = ((Number) JsonPath.read(body, "$.id")).longValue();
        body = mvc.perform(post("/api/v1/chapters/" + chapterId + "/control-quiz")
                        .header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"Contrôle " + suffix + "\"}"))
                .andReturn().getResponse().getContentAsString();
        long quizId = ((Number) JsonPath.read(body, "$.id")).longValue();
        mvc.perform(post("/api/v1/quizzes/" + quizId + "/questions").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"statement\":\"Combien font 2 + 2 ?\","
                                + "\"type\":\"SINGLE_CHOICE\",\"position\":1,\"options\":["
                                + "{\"label\":\"Quatre\",\"correct\":true,\"position\":1},"
                                + "{\"label\":\"Cinq\",\"correct\":false,\"position\":2}]}"))
                .andExpect(status().is2xxSuccessful());
        mvc.perform(post("/api/v1/courses/" + courseId + "/publish").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk());

        String learner = withRole("mt-learner-" + suffix + "@example.com", RoleName.LEARNER);
        mvc.perform(post("/api/v1/courses/" + courseId + "/enroll").header("Authorization", "Bearer " + learner))
                .andExpect(status().is2xxSuccessful());
        String url = "/api/v1/quizzes/" + quizId + "?displayLanguage=de";
        waitFor(() -> JsonPath.read(mvc.perform(get(url).header("Authorization", "Bearer " + learner))
                .andReturn().getResponse().getContentAsString(), "$.questions[0].options[0].label"), "[de] Quatre");
        mvc.perform(get(url).header("Authorization", "Bearer " + learner))
                .andExpect(jsonPath("$.title").value("[de] Contrôle " + suffix))
                .andExpect(jsonPath("$.questions[0].statement").value("[de] Combien font 2 + 2 ?"));
        mvc.perform(get("/api/v1/courses/" + courseId + "/quizzes?displayLanguage=de")
                        .header("Authorization", "Bearer " + learner))
                .andExpect(jsonPath("$.controls[0].title").value("[de] Contrôle " + suffix));
        // Le formateur garde l'original (il le modifie)
        mvc.perform(get(url).header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.questions[0].statement").value("Combien font 2 + 2 ?"));
    }

    @Test
    void etat_et_traduction_du_catalogue_reserves_a_ladmin() throws Exception {
        String prof = instructor("mt-prof2-" + suffix + "@example.com");
        mvc.perform(get("/api/v1/admin/translations/status").header("Authorization", "Bearer " + prof))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/courses/translate").header("Authorization", "Bearer " + prof))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/quizzes/translate").header("Authorization", "Bearer " + prof))
                .andExpect(status().isForbidden());
        String admin = withRole("mt-adm-" + suffix + "@example.com", RoleName.ADMIN);
        mvc.perform(get("/api/v1/admin/translations/status").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
        mvc.perform(post("/api/v1/admin/courses/translate").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courses").isNumber());
        mvc.perform(post("/api/v1/admin/quizzes/translate").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizzes").isNumber());
    }

    // ---------- outils ----------

    private String title(String slug, String lang) throws Exception {
        String body = mvc.perform(get("/api/v1/courses/" + slug + "?displayLanguage=" + lang))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.title");
    }

    /** Relit jusqu'à obtenir la valeur attendue (traduction en arrière-plan), 5 s au plus. */
    private static String waitFor(Callable<String> read, String expected) throws Exception {
        String value = null;
        for (int i = 0; i < 50; i++) {
            value = read.call();
            if (expected.equals(value)) {
                return value;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Attendu « " + expected + " », obtenu « " + value + " »");
    }

    private long publishedCourse(String token, String title) throws Exception {
        String body = mvc.perform(post("/api/v1/courses").header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"language\":\"fr\",\"price\":0}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();
        mvc.perform(post("/api/v1/courses/" + id + "/publish").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        return id;
    }

    private String slug(String token, long id) throws Exception {
        String body = mvc.perform(get("/api/v1/instructor/courses").header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString();
        List<String> slugs = JsonPath.read(body, "$[?(@.id == " + id + ")].slug");
        return slugs.get(0);
    }

    private String instructor(String email) throws Exception {
        return withRole(email, RoleName.INSTRUCTOR);
    }

    private String withRole(String email, RoleName role) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test\"}"))
                .andExpect(status().isCreated());
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        user.getRoles().add(roleRepository.findByName(role).orElseThrow());
        userRepository.save(user);
        String body = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }
}
