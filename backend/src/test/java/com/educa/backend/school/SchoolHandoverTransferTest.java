package com.educa.backend.school;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Licences école : passation de la gestion, suppression du compte du gestionnaire, transfert de licence. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SchoolHandoverTransferTest {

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
        admin = account("adm-ho-" + suffix, RoleName.ADMIN)[0];
    }

    @Test
    void passation_puis_suppression_du_compte() throws Exception {
        String[] manager = schoolWithManager("mgr-ho-" + suffix, "H" + suffix);
        account("next-ho-" + suffix, null);

        // Avec une licence en cours, le gestionnaire ne peut pas supprimer son compte
        mvc.perform(post("/api/v1/auth/me/close").header("Authorization", "Bearer " + manager[0])
                        .contentType(APPLICATION_JSON).content("{\"password\":\"password123\"}"))
                .andExpect(status().isConflict());

        // Passation : mauvais mot de passe, compte inconnu, puis réussite
        handover(manager[0], "next-ho-" + suffix + "@example.com", "faux").andExpect(status().isBadRequest());
        handover(manager[0], "inconnu-" + suffix + "@example.com", "password123").andExpect(status().isNotFound());
        handover(manager[0], "next-ho-" + suffix + "@example.com", "password123").andExpect(status().isNoContent());

        // Le nouveau gestionnaire voit l'école, l'ancien n'en gère plus
        String next = refreshed(login("next-ho-" + suffix + "@example.com")[1]);
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + next))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.school.code").value("H" + suffix));
        String old = refreshed(manager[1]);
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + old))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/me/close").header("Authorization", "Bearer " + old)
                        .contentType(APPLICATION_JSON).content("{\"password\":\"password123\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void transfert_de_licence_valide_par_ladmin() throws Exception {
        String[] from = schoolWithManager("mgr-tf-" + suffix, "F" + suffix);
        String[] to = schoolWithManager("mgr-tt-" + suffix, "T" + suffix);
        long level = levelId();
        mvc.perform(post("/api/v1/me/school/students").header("Authorization", "Bearer " + from[0])
                        .contentType(APPLICATION_JSON).content("{\"fullName\":\"Awa\",\"gradeLevelId\":" + level + "}"))
                .andExpect(status().isCreated());

        transfer(from[0], "F" + suffix).andExpect(status().isBadRequest());
        transfer(from[0], "INCONNU" + suffix).andExpect(status().isNotFound());
        transfer(from[0], "t" + suffix).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.toSchoolName").value("École T" + suffix));
        transfer(from[0], "T" + suffix).andExpect(status().isConflict());

        // Annulation puis nouvelle demande
        mvc.perform(delete("/api/v1/me/school/license-transfer").header("Authorization", "Bearer " + from[0]))
                .andExpect(status().isNoContent());
        String body = transfer(from[0], "T" + suffix).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.id");

        mvc.perform(post("/api/v1/admin/license-transfers/" + id + "/approve").header("Authorization", "Bearer " + from[0]))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/license-transfers?status=PENDING").header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$[?(@.id == " + id + ")]", hasSize(1)));
        mvc.perform(post("/api/v1/admin/license-transfers/" + id + "/approve").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(post("/api/v1/admin/license-transfers/" + id + "/approve").header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict());

        // L'école d'origine n'a plus de licence ni d'élève actif ; la destinataire a reçu une licence de transfert
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + from[0]))
                .andExpect(jsonPath("$.school.currentLicense").doesNotExist())
                .andExpect(jsonPath("$.usedSeats").value(0));
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + to[0]))
                .andExpect(jsonPath("$.school.licenses", hasSize(2)))
                .andExpect(jsonPath("$.school.licenses[?(@.source == 'TRANSFER')].price", hasSize(1)));
        // Sans licence ni élève, le gestionnaire d'origine peut supprimer son compte
        mvc.perform(post("/api/v1/auth/me/close").header("Authorization", "Bearer " + from[0])
                        .contentType(APPLICATION_JSON).content("{\"password\":\"password123\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void transfert_refuse_avec_motif() throws Exception {
        String[] from = schoolWithManager("mgr-rf-" + suffix, "R" + suffix);
        schoolWithManager("mgr-rt-" + suffix, "S" + suffix);
        String body = transfer(from[0], "S" + suffix).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.id");
        mvc.perform(post("/api/v1/admin/license-transfers/" + id + "/reject").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"reason\":\"Justificatif manquant\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(get("/api/v1/me/school/license-transfer").header("Authorization", "Bearer " + from[0]))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.adminReason").value("Justificatif manquant"));
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + from[0]))
                .andExpect(jsonPath("$.school.currentLicense").exists());
    }

    // ---------- outils ----------

    private org.springframework.test.web.servlet.ResultActions handover(String token, String email, String password)
            throws Exception {
        return mvc.perform(post("/api/v1/me/school/handover").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private org.springframework.test.web.servlet.ResultActions transfer(String token, String code) throws Exception {
        return mvc.perform(post("/api/v1/me/school/license-transfer").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content("{\"targetCode\":\"" + code + "\",\"reason\":\"Fermeture\"}"));
    }

    private long levelId() throws Exception {
        String body = mvc.perform(get("/api/v1/grade-levels")).andReturn().getResponse().getContentAsString();
        java.util.List<Number> ids = JsonPath.read(body, "$[?(@.code == '6E')].id");
        return ids.get(0).longValue();
    }

    /** École créée par l'admin, gestionnaire désigné, licence payée de 30 places : jetons du gestionnaire. */
    private String[] schoolWithManager(String name, String code) throws Exception {
        String school = mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"École " + code + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number schoolId = JsonPath.read(school, "$.id");
        String[] tokens = account(name, null);
        mvc.perform(put("/api/v1/admin/schools/" + schoolId + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"" + name + "@example.com\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/schools/" + schoolId + "/licenses").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"seats\":30,\"durationDays\":365,\"price\":149}"))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/refresh").contentType(APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + tokens[1] + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new String[] {JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken")};
    }

    private String refreshed(String refreshToken) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/refresh").contentType(APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private String[] login(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new String[] {JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken")};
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
        return login(email);
    }
}
