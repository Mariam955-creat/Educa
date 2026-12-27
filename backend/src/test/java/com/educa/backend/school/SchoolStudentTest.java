package com.educa.backend.school;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Module école, étape 3 : comptes élèves (création, import CSV, places, identifiants, mot de passe provisoire). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SchoolStudentTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    private String suffix;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        String nano = String.valueOf(System.nanoTime());
        suffix = nano.substring(nano.length() - 7);
        admin = account("adm-stu-" + suffix, RoleName.ADMIN)[0];
    }

    @Test
    void un_eleve_cree_se_connecte_avec_son_identifiant_et_change_son_mot_de_passe() throws Exception {
        String code = "E" + suffix;
        String manager = schoolWithManager("mgr-e-" + suffix, code, null);
        long level = levelId("6E");

        // Sans licence en cours, pas d'élève
        createStudent(manager, "Awa Diop", level, null).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/me/school/trial").header("Authorization", "Bearer " + manager))
                .andExpect(status().isOk());

        String body = createStudent(manager, "Awa Diop", level, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.student.username").value(code + "-0001"))
                .andExpect(jsonPath("$.student.gradeLevel.code").value("6E"))
                .andExpect(jsonPath("$.student.passwordPending").value(true))
                .andReturn().getResponse().getContentAsString();
        String password = JsonPath.read(body, "$.password");
        assertThat(password).hasSize(10).matches(".*[a-z].*").matches(".*[0-9].*");

        // Connexion par identifiant (insensible à la casse) ; mot de passe provisoire signalé
        String login = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content(credentials(code.toLowerCase() + "-0001", password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value(code + "-0001"))
                .andExpect(jsonPath("$.user.mustChangePassword").value(true))
                .andExpect(jsonPath("$.user.emailNotifications").value(false))
                .andReturn().getResponse().getContentAsString();
        String studentToken = JsonPath.read(login, "$.accessToken");
        mvc.perform(post("/api/v1/auth/me/password").header("Authorization", "Bearer " + studentToken)
                        .contentType(APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + password + "\",\"newPassword\":\"nouveau123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false));

        mvc.perform(get("/api/v1/me/school/students").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].passwordPending").value(false));
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.usedSeats").value(1));
    }

    @Test
    void les_places_de_la_licence_limitent_les_eleves_actifs() throws Exception {
        String manager = schoolWithManager("mgr-s-" + suffix, "S" + suffix, 2);
        long level = levelId("TLE");

        createStudent(manager, "Élève A", level, "a1").andExpect(status().isCreated())
                .andExpect(jsonPath("$.student.matricule").value("A1"));
        createStudent(manager, "Élève B", level, "A1").andExpect(status().isConflict());
        String second = createStudent(manager, "Élève B", level, null).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        createStudent(manager, "Élève C", level, null).andExpect(status().isConflict());

        // Archiver libère une place et ferme l'accès de l'élève
        Number secondId = JsonPath.read(second, "$.student.id");
        mvc.perform(patch("/api/v1/me/school/students/" + secondId).header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(credentials(
                        JsonPath.read(second, "$.student.username"), JsonPath.read(second, "$.password"))))
                // élève archivé : connexion refusée, avec la raison
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SCHOOL_ACCOUNT_ARCHIVED"));
        createStudent(manager, "Élève C", level, null).andExpect(status().isCreated());
        mvc.perform(patch("/api/v1/me/school/students/" + secondId).header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON).content("{\"active\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    void import_csv_tout_ou_rien() throws Exception {
        String code = "I" + suffix;
        String manager = schoolWithManager("mgr-i-" + suffix, code, 3);

        String bad = "Nom;Niveau;Matricule\nAwa Diop;6E;M1\n;Terminale;M2\nMoussa Ba;CM2;M1\n";
        importCsv(manager, bad)
                .andExpect(jsonPath("$.created", hasSize(0)))
                .andExpect(jsonPath("$.errors[*].line").value(org.hamcrest.Matchers.contains(3, 4, 4)));
        mvc.perform(get("/api/v1/me/school/students").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.content", hasSize(0)));

        // BOM d'Excel, guillemets, niveau par code ou par nom, matricule facultatif, lignes vides ignorées
        String good = "\uFEFFNom;Niveau;Matricule\r\n\"Diop; Awa\";6e;\r\n\r\nMoussa Ba;terminale;m7\r\n";
        importCsv(manager, good)
                .andExpect(jsonPath("$.errors", hasSize(0)))
                .andExpect(jsonPath("$.created", hasSize(2)))
                .andExpect(jsonPath("$.created[0].student.fullName").value("Diop; Awa"))
                .andExpect(jsonPath("$.created[0].student.username").value(code + "-0001"))
                .andExpect(jsonPath("$.created[1].student.username").value(code + "-M7"))
                .andExpect(jsonPath("$.created[1].student.gradeLevel.code").value("TLE"));

        // Plus d'élèves que de places libres
        importCsv(manager, "name,level\nA,6E\nB,6E\n")
                .andExpect(jsonPath("$.created", hasSize(0)))
                .andExpect(jsonPath("$.errors[0].line").value(0));
        importCsv(manager, "prenom;classe\nA;6E\n")
                .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.startsWith("En-tête attendu")));
    }

    @Test
    void reinitialisation_du_mot_de_passe_et_fiches_pdf() throws Exception {
        String manager = schoolWithManager("mgr-r-" + suffix, "R" + suffix, 5);
        String body = createStudent(manager, "Fatou Sow", levelId("3E"), null)
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.student.id");
        String username = JsonPath.read(body, "$.student.username");
        String oldPassword = JsonPath.read(body, "$.password");

        String reset = mvc.perform(post("/api/v1/me/school/students/" + id + "/reset-password")
                        .header("Authorization", "Bearer " + manager))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newPassword = JsonPath.read(reset, "$.password");
        mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(credentials(username, oldPassword)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(credentials(username, newPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(true));

        mvc.perform(post("/api/v1/me/school/students/credentials-pdf").header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON)
                        .content("{\"students\":[{\"id\":" + id + ",\"password\":\"" + newPassword + "\"}]}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"));

        // Un autre gestionnaire ne voit pas cet élève ; un apprenant n'a pas accès à l'espace école
        String other = schoolWithManager("mgr-r2-" + suffix, "Q" + suffix, 5);
        mvc.perform(post("/api/v1/me/school/students/" + id + "/reset-password")
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/me/school/students/credentials-pdf").header("Authorization", "Bearer " + other)
                        .contentType(APPLICATION_JSON)
                        .content("{\"students\":[{\"id\":" + id + ",\"password\":\"x\"}]}"))
                .andExpect(status().isNotFound());
        String learner = account("lea-stu-" + suffix, null)[0];
        mvc.perform(get("/api/v1/me/school/students").header("Authorization", "Bearer " + learner))
                .andExpect(status().isForbidden());
    }

    // ---------- outils ----------

    @Test
    void lecole_bloque_un_eleve_qui_est_deconnecte_et_informe() throws Exception {
        String code = "B" + suffix;
        String manager = schoolWithManager("mgr-b-" + suffix, code, 5);
        String body = createStudent(manager, "Moussa Ba", levelId("5E"), null)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.student.id");
        String password = JsonPath.read(body, "$.password");
        String login = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content(credentials(code + "-0001", password)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String studentToken = JsonPath.read(login, "$.accessToken");

        mvc.perform(patch("/api/v1/me/school/students/" + id).header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON).content("{\"suspended\":true,\"suspensionReason\":\"Comportement\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suspended").value(true))
                .andExpect(jsonPath("$.suspensionReason").value("Comportement"))
                .andExpect(jsonPath("$.active").value(true));

        // Déconnecté tout de suite : son jeton encore valide est refusé
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isUnauthorized());
        // À la connexion, il apprend que son école l'a bloqué (le motif reste privé)
        mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(credentials(code + "-0001", password)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SCHOOL_ACCOUNT_SUSPENDED"))
                .andExpect(jsonPath("$.details.school").value("École " + code))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Comportement"))));
        // Mauvais mot de passe : rien n'est révélé
        mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(credentials(code + "-0001", "faux12345")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").doesNotExist());
        // Il garde sa place
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.usedSeats").value(1));

        mvc.perform(patch("/api/v1/me/school/students/" + id).header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON).content("{\"suspended\":false}"))
                .andExpect(jsonPath("$.suspended").value(false))
                .andExpect(jsonPath("$.suspensionReason").doesNotExist());
        mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(credentials(code + "-0001", password)))
                .andExpect(status().isOk());
    }

    private ResultActions createStudent(String manager, String name, long level, String matricule) throws Exception {
        return mvc.perform(post("/api/v1/me/school/students").header("Authorization", "Bearer " + manager)
                .contentType(APPLICATION_JSON).content("{\"fullName\":\"" + name + "\",\"gradeLevelId\":" + level
                        + (matricule != null ? ",\"matricule\":\"" + matricule + "\"" : "") + "}"));
    }

    private ResultActions importCsv(String manager, String csv) throws Exception {
        return mvc.perform(multipart("/api/v1/me/school/students/import")
                        .file(new MockMultipartFile("file", "eleves.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + manager))
                .andExpect(status().isOk());
    }

    private static String credentials(String login, String password) {
        return "{\"email\":\"" + login + "\",\"password\":\"" + password + "\"}";
    }

    private long levelId(String code) throws Exception {
        String body = mvc.perform(get("/api/v1/grade-levels")).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$[?(@.code == '" + code + "')].id");
        return ids.get(0).longValue();
    }

    /** École créée par l'admin, gestionnaire désigné, licence de {@code seats} places si demandé. */
    private String schoolWithManager(String name, String code, Integer seats) throws Exception {
        String school = mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"École " + code + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number schoolId = JsonPath.read(school, "$.id");
        String[] tokens = account(name, null);
        mvc.perform(put("/api/v1/admin/schools/" + schoolId + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"" + name + "@example.com\"}"))
                .andExpect(status().isOk());
        if (seats != null) {
            mvc.perform(post("/api/v1/admin/schools/" + schoolId + "/licenses").header("Authorization", "Bearer " + admin)
                            .contentType(APPLICATION_JSON).content("{\"seats\":" + seats + ",\"durationDays\":365}"))
                    .andExpect(status().isCreated());
        }
        String refreshed = mvc.perform(post("/api/v1/auth/refresh").contentType(APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + tokens[1] + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(refreshed, "$.accessToken");
    }

    /** Compte inscrit et connecté : jeton d'accès et jeton de rafraîchissement. */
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
                        .content(credentials(email, "password123")))
                .andReturn().getResponse().getContentAsString();
        return new String[] {JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken")};
    }
}
