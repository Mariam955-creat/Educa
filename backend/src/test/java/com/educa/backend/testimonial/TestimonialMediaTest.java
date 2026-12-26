package com.educa.backend.testimonial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.certificate.CertificateIssuedEvent;
import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Module « Témoignages », étape T.2 : vidéo du témoignage et invitation unique à témoigner. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TestimonialMediaTest {

    private static final String TEXT = "Grâce à Omnia j'ai appris Python à mon rythme et obtenu mon certificat.";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private ApplicationEventPublisher events;

    /** En-tête minimal d'un fichier MP4 (boîte « ftyp »), reconnu par la détection de type. */
    private static final byte[] MP4 = {
            0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0, 0, 0, 0, 'm', 'p', '4', '2', 'i', 's', 'o', 'm' };

    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 'I', 'H', 'D', 'R' };

    private String suffix;
    private String admin;
    private String manager;

    @BeforeEach
    void setUp() throws Exception {
        String nano = String.valueOf(System.nanoTime());
        suffix = nano.substring(nano.length() - 7);
        admin = account("adm-tst-" + suffix, RoleName.ADMIN)[0];
    }

    @Test
    void la_video_repasse_en_attente_et_n_est_publique_qu_apres_validation() throws Exception {
        String prof = account("prof-vid-" + suffix, RoleName.INSTRUCTOR)[0];
        String other = account("other-vid-" + suffix, null)[0];
        publishedCourse(prof, "Cours vidéo", "0");
        String body = save(prof, "INSTRUCTOR", TEXT, 5, true).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.testimonial.id")).longValue();
        approve(id);

        upload(other, MP4, "video.mp4").andExpect(status().isNotFound());
        upload(prof, PNG, "faux.mp4").andExpect(status().isUnsupportedMediaType());
        upload(prof, MP4, "video.mp4").andExpect(status().isOk())
                .andExpect(jsonPath("$.testimonial.hasVideo").value(true))
                .andExpect(jsonPath("$.testimonial.status").value("PENDING"));

        mvc.perform(get("/api/v1/testimonials/" + id + "/video")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/testimonials/" + id + "/video").header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/testimonials/" + id + "/video").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk()).andExpect(content().contentType("video/mp4"));
        mvc.perform(get("/api/v1/testimonials/" + id + "/video").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());

        approve(id);
        mvc.perform(get("/api/v1/testimonials/" + id + "/video")).andExpect(status().isOk())
                .andExpect(content().contentType("video/mp4"));
        mvc.perform(get("/api/v1/testimonials?audience=INSTRUCTOR"))
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")].hasVideo").value(org.hamcrest.Matchers.contains(true)));

        mvc.perform(delete("/api/v1/me/testimonial/video").header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.testimonial.hasVideo").value(false))
                .andExpect(jsonPath("$.testimonial.status").value("APPROVED"));
        mvc.perform(get("/api/v1/testimonials/" + id + "/video")).andExpect(status().isNotFound());
    }

    @Test
    void un_formateur_est_invite_une_seule_fois_a_son_premier_cours_publie() throws Exception {
        String prof = account("prof-inv-" + suffix, RoleName.INSTRUCTOR)[0];
        assertThat(invitations(prof)).isEmpty();
        publishedCourse(prof, "Premier cours", "0");
        assertThat(invitations(prof)).containsExactly("INSTRUCTOR");
        publishedCourse(prof, "Deuxième cours", "0");
        assertThat(invitations(prof)).containsExactly("INSTRUCTOR");
    }

    @Test
    void ecole_et_apprenant_certifie_invites_mais_jamais_un_eleve() throws Exception {
        school("I" + suffix);
        assertThat(invitations(manager)).containsExactly("SCHOOL");

        // apprenant : invité au certificat (évènement publié par le module certificate)
        String prof = account("prof-cert-" + suffix, RoleName.INSTRUCTOR)[0];
        String learnerName = "learn-cert-" + suffix;
        String learner = account(learnerName, null)[0];
        long course = publishedCourse(prof, "Cours certifiant", "0");
        enroll(learner, course).andExpect(status().isCreated());
        followAll(prof, learner, course);
        long learnerId = userRepository.findByEmailIgnoreCase(learnerName + "@example.com").orElseThrow().getId();
        events.publishEvent(new CertificateIssuedEvent(learnerId, course));
        events.publishEvent(new CertificateIssuedEvent(learnerId, course));
        assertThat(invitations(learner)).containsExactly("LEARNER");

        // élève d'école : jamais invité
        String eleve = student("Awa", "6E");
        openToSchools(course, "6E");
        enroll(eleve, course).andExpect(status().isCreated());
        String me = mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + eleve))
                .andReturn().getResponse().getContentAsString();
        events.publishEvent(new CertificateIssuedEvent(((Number) JsonPath.read(me, "$.id")).longValue(), course));
        assertThat(invitations(eleve)).isEmpty();
    }

    /** Profils des invitations à témoigner reçues (champ « détail » des notifications). */
    private List<String> invitations(String token) throws Exception {
        String body = mvc.perform(get("/api/v1/me/notifications").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.items[?(@.type == 'TESTIMONIAL_INVITE')].detail");
    }

    private void approve(long id) throws Exception {
        mvc.perform(post("/api/v1/admin/testimonials/" + id + "/approve").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions upload(String token, byte[] bytes, String name)
            throws Exception {
        return mvc.perform(multipart("/api/v1/me/testimonial/video")
                .file(new MockMultipartFile("file", name, "video/mp4", bytes))
                .header("Authorization", "Bearer " + token));
    }

    private org.springframework.test.web.servlet.ResultActions save(String token, String audience, String text,
            int stars, boolean consent) throws Exception {
        return mvc.perform(put("/api/v1/me/testimonial").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"audience\":\"" + audience + "\",\"body\":\"" + text + "\",\"stars\":" + stars
                        + ",\"language\":\"fr\",\"consent\":" + consent + "}"));
    }

    /** Ajoute un chapitre et un contenu au cours, puis le fait terminer par l'apprenant (100 %). */
    private void followAll(String prof, String learner, long courseId) throws Exception {
        String chapter = mvc.perform(post("/api/v1/courses/" + courseId + "/chapters").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"Chapitre\",\"position\":1}"))
                .andReturn().getResponse().getContentAsString();
        long chapterId = ((Number) JsonPath.read(chapter, "$.id")).longValue();
        String content = mvc.perform(post("/api/v1/chapters/" + chapterId + "/contents").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON)
                        .content("{\"type\":\"TEXT\",\"title\":\"Lecon\",\"position\":1,\"textBody\":\"x\"}"))
                .andReturn().getResponse().getContentAsString();
        long contentId = ((Number) JsonPath.read(content, "$.id")).longValue();
        mvc.perform(post("/api/v1/contents/" + contentId + "/complete").header("Authorization", "Bearer " + learner))
                .andExpect(status().isOk());
    }

    /** École avec gestionnaire et licence de 10 places. */
    private void school(String code) throws Exception {
        String school = mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Collège " + code + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(school, "$.id")).longValue();
        String[] tokens = account("mgr-" + code.toLowerCase(), null);
        mvc.perform(put("/api/v1/admin/schools/" + id + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"mgr-" + code.toLowerCase() + "@example.com\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/schools/" + id + "/licenses").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"seats\":10,\"durationDays\":365,\"price\":0}"))
                .andExpect(status().isCreated());
        manager = refresh(tokens[1]);
    }

    // ---------- outils ----------

    private org.springframework.test.web.servlet.ResultActions enroll(String token, long courseId) throws Exception {
        return mvc.perform(post("/api/v1/courses/" + courseId + "/enroll").header("Authorization", "Bearer " + token));
    }

    /** Élève créé par le gestionnaire : identifiant et mot de passe provisoire. */
    private String[] createStudent(String name, String level) throws Exception {
        String body = mvc.perform(post("/api/v1/me/school/students").header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON)
                        .content("{\"fullName\":\"" + name + "\",\"gradeLevelId\":" + levelId(level) + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new String[] {JsonPath.read(body, "$.student.username"), JsonPath.read(body, "$.password")};
    }

    /** Élève connecté, mot de passe provisoire déjà changé. */
    private String student(String name, String level) throws Exception {
        String[] created = createStudent(name, level);
        String login = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + created[0] + "\",\"password\":\"" + created[1] + "\"}"))
                .andReturn().getResponse().getContentAsString();
        String changed = mvc.perform(post("/api/v1/auth/me/password")
                        .header("Authorization", "Bearer " + JsonPath.read(login, "$.accessToken"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + created[1] + "\",\"newPassword\":\"eleve1234\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(changed, "$.accessToken");
    }

    private long publishedCourse(String prof, String title, String price) throws Exception {
        String body = mvc.perform(post("/api/v1/courses").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"" + title + " " + suffix + "\",\"language\":\"fr\",\"price\":" + price + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();
        mvc.perform(post("/api/v1/courses/" + id + "/publish").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk());
        return id;
    }

    /** L'admin ouvre directement le cours aux écoles pour ce niveau (confirmé d'office). */
    private void openToSchools(long courseId, String level) throws Exception {
        mvc.perform(put("/api/v1/courses/" + courseId + "/school-access").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON)
                        .content("{\"schoolEligible\":true,\"gradeLevelIds\":[" + levelId(level) + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmed").value(true));
    }

    private long levelId(String code) throws Exception {
        String body = mvc.perform(get("/api/v1/grade-levels")).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$[?(@.code == '" + code + "')].id");
        return ids.get(0).longValue();
    }

    private String refresh(String refreshToken) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/refresh").contentType(APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private String[] account(String name, RoleName role) throws Exception {
        String email = name + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test " + name + "\"}"))
                .andExpect(status().isCreated());
        if (role != null) {
            User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
            user.getRoles().add(roleRepository.findByName(role).orElseThrow());
            userRepository.save(user);
        }
        String body = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        return new String[] {JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken")};
    }
}
