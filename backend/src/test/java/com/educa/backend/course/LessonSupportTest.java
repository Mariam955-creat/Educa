package com.educa.backend.course;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.user.Role;
import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Supports facultatifs d'une leçon (version allégée de la structure des cours, V34). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LessonSupportTest {

    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };
    private static final byte[] PDF = "%PDF-1.4\n%\u00e2\u00e3\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    void une_lecon_cumule_texte_exercice_photo_et_document_et_chacun_se_retire() throws Exception {
        String prof = instructorToken("ls-prof1@example.com");
        long chapterId = chapter(prof, "ls-cours-1");
        long lessonId = id(mvc.perform(post("/api/v1/chapters/" + chapterId + "/contents")
                        .header("Authorization", "Bearer " + prof).contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Les boucles\",\"position\":1,\"textBody\":\"Une boucle répète.\","
                                + "\"exerciseBody\":\"Affichez 1 à 3.\",\"exerciseSolution\":\"for i in range(1, 4)\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("TEXT"))
                .andExpect(jsonPath("$.exerciseBody").value("Affichez 1 à 3."))
                .andExpect(jsonPath("$.hasImage").value(false))
                .andReturn().getResponse().getContentAsString());

        mvc.perform(multipart("/api/v1/contents/" + lessonId + "/image")
                        .file(new MockMultipartFile("file", "schema.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasImage").value(true))
                .andExpect(jsonPath("$.type").value("TEXT"));
        mvc.perform(multipart("/api/v1/contents/" + lessonId + "/document")
                        .file(new MockMultipartFile("file", "fiche.pdf", "application/pdf", PDF))
                        .header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasFile").value(true))
                .andExpect(jsonPath("$.fileName").value("fiche.pdf"))
                .andExpect(jsonPath("$.type").value("DOCUMENT"))
                .andExpect(jsonPath("$.textBody").value("Une boucle répète."));

        mvc.perform(get("/api/v1/contents/" + lessonId + "/image").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        // la légende et l'exercice se modifient avec la leçon ; un champ vide retire le support
        mvc.perform(put("/api/v1/contents/" + lessonId).header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Les boucles\",\"position\":1,\"textBody\":\"Une boucle répète.\","
                                + "\"imageCaption\":\"Schéma d'une boucle\",\"exerciseBody\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageCaption").value("Schéma d'une boucle"))
                .andExpect(jsonPath("$.exerciseBody").doesNotExist())
                .andExpect(jsonPath("$.type").value("DOCUMENT"));

        mvc.perform(delete("/api/v1/contents/" + lessonId + "/document").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasFile").value(false))
                .andExpect(jsonPath("$.type").value("TEXT"));
        mvc.perform(get("/api/v1/contents/" + lessonId + "/document").header("Authorization", "Bearer " + prof))
                .andExpect(status().isNotFound());
    }

    @Test
    void la_photo_n_accepte_que_des_images() throws Exception {
        String prof = instructorToken("ls-prof2@example.com");
        long lessonId = textLesson(prof, chapter(prof, "ls-cours-2"));

        mvc.perform(multipart("/api/v1/contents/" + lessonId + "/image")
                        .file(new MockMultipartFile("file", "photo.png", "image/png", PDF))
                        .header("Authorization", "Bearer " + prof))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void les_supports_d_une_lecon_sont_reserves_au_proprietaire_et_aux_inscrits() throws Exception {
        String prof = instructorToken("ls-prof3@example.com");
        long lessonId = textLesson(prof, chapter(prof, "ls-cours-3"));
        mvc.perform(multipart("/api/v1/contents/" + lessonId + "/image")
                        .file(new MockMultipartFile("file", "schema.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk());

        String other = instructorToken("ls-prof4@example.com");
        mvc.perform(multipart("/api/v1/contents/" + lessonId + "/image")
                        .file(new MockMultipartFile("file", "schema.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/contents/" + lessonId + "/image").header("Authorization", "Bearer " + other))
                .andExpect(status().isForbidden());
    }

    @Test
    void un_cours_avec_une_lecon_sans_aucun_support_ne_peut_pas_etre_soumis() throws Exception {
        String prof = instructorToken("ls-prof5@example.com");
        long courseId = course(prof, "ls-cours-5");
        long chapterId = id(mvc.perform(post("/api/v1/courses/" + courseId + "/chapters")
                        .header("Authorization", "Bearer " + prof).contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Chapitre 1\",\"position\":1}"))
                .andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/v1/chapters/" + chapterId + "/contents").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"Leçon vide\",\"position\":1}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/courses/" + courseId + "/submit-review").header("Authorization", "Bearer " + prof))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Leçon vide")));
    }

    // ---------- helpers ----------

    private long chapter(String token, String courseTitle) throws Exception {
        long courseId = course(token, courseTitle);
        return id(mvc.perform(post("/api/v1/courses/" + courseId + "/chapters")
                        .header("Authorization", "Bearer " + token).contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Chapitre 1\",\"position\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private long course(String token, String title) throws Exception {
        return id(mvc.perform(post("/api/v1/courses").header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"" + title + "\",\"language\":\"fr\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private long textLesson(String token, long chapterId) throws Exception {
        return id(mvc.perform(post("/api/v1/chapters/" + chapterId + "/contents")
                        .header("Authorization", "Bearer " + token).contentType(APPLICATION_JSON)
                        .content("{\"type\":\"TEXT\",\"title\":\"Leçon\",\"position\":1,\"textBody\":\"x\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private static long id(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String instructorToken(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test\"}"))
                .andExpect(status().isCreated());
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        Role instructor = roleRepository.findByName(RoleName.INSTRUCTOR).orElseThrow();
        user.getRoles().add(instructor);
        userRepository.save(user);
        String response = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.accessToken");
    }
}
