package com.sport.service.web.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.sport.service.configurations.SecurityConfiguration;
import com.sport.service.exceptions.GlobalExceptionHandler;
import com.sport.service.exceptions.NotFoundException;
import com.sport.service.services.CatalogSubmissionService;
import com.sport.service.services.CoachService;
import com.sport.service.services.PlaceService;
import com.sport.service.web.models.place.ListPlaceResponse;

import jakarta.servlet.Filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

@SpringJUnitConfig({SecurityConfiguration.class, CatalogAdminApiTest.Config.class})
@WebAppConfiguration
@TestPropertySource(properties = {"jwt.secret=catalog-admin-tests-secret-at-least-32-bytes", "telegram.secondAdminId=20"})
class CatalogAdminApiTest {
    @Test
    void coachRangesAreBoundAndPassedToService() throws Exception {
        mvc.perform(
                        get("/api/coaches")
                                .param("ageFrom", "25")
                                .param("ageTo", "40")
                                .param("experienceFrom", "0")
                                .param("experienceTo", "10")
                                .header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isOk());
        verify(coaches).findAllCoaches(null, null, null, null, null, false, 25, 40, 0, 10);
        mvc.perform(
                        get("/api/coaches")
                                .param("ageFrom", "abc")
                                .header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/coaches").param("ageFrom", "25"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void profileIsAvailableToSubscribersButEditingRemainsAdminOnly() throws Exception {
        var profile =
                com.sport.service.web.models.coach.CoachResponse.builder()
                        .id(1L)
                        .name("Тренер")
                        .build();
        when(coaches.getProfile(1L, false)).thenReturn(profile);
        when(coaches.getProfile(1L, true)).thenReturn(profile);
        mvc.perform(get("/api/coaches/1/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/coaches/1/profile").header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Тренер"));
        mvc.perform(get("/api/coaches/1/profile").header("Authorization", token("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/coaches/1").header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isForbidden());
        verify(coaches).getProfile(1L, false);
        verify(coaches).getProfile(1L, true);
        verify(coaches, never()).getForEditing(anyLong());
    }

    @Test
    void subscriberCanPagePlacesAndLegacyMapRequestRemainsAvailable() throws Exception {
        var response = new ListPlaceResponse(List.of());
        response.setPage(1);
        response.setSize(20);
        response.setTotalElements(45L);
        response.setTotalPages(3);
        when(places.findPage(null, null, null, "GYM", null, 1, 20)).thenReturn(response);
        mvc.perform(
                        get("/api/places")
                                .param("page", "1")
                                .param("placeType", "GYM")
                                .header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.size").value(20));
        mvc.perform(
                        get("/api/places")
                                .param("placeType", "GYM")
                                .header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isOk());
        verify(places).findAll(null, null, null, "GYM", null);
        mvc.perform(get("/api/places").param("page", "0")).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidPageParametersReturnBadRequest() throws Exception {
        for (String[] args :
                new String[][] {{"-1", "20"}, {"0", "0"}, {"0", "101"}, {"abc", "20"}}) {
            mvc.perform(
                            get("/api/places")
                                    .param("page", args[0])
                                    .param("size", args[1])
                                    .header("Authorization", token("SUBSCRIBER")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(places);
    }

    private static final String PLACE =
            """
            {"name":"Зал","district":"SOVETSKYY","subdistrict":null,"placeType":"GYM",
             "outdoor":false,"address":"ул. Спортивная, 1","coordinates":"51.65, 39.15"}
            """;
    private static final String COACH =
            """
{"subscriberUsername":"@trainer","name":"Тренер","sportTypes":["Футбол"],
 "description":"Занятия","age":30,"sex":"Мужчина","yearsOfExperience":5,
 "education":"Спортивное","phoneNumber":"+79991234567","monthsForSubscriptionToBeCoach":3,
 "showInWeb":true,"workPlacesNames":[]}
""";
    @Autowired WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    Filter security;

    @Autowired CatalogSubmissionService submissions;
    @Autowired PlaceService places;
    @Autowired CoachService coaches;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        reset(places, coaches, submissions);
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
    }

    @Test
    void onlyAdminCanReadFormsAndMutateCatalogs() throws Exception {
        for (String role : new String[] {"SUBSCRIBER", ""}) {
            int expected = role.isEmpty() ? 401 : 403;
            for (String catalog : new String[] {"places", "coaches"}) {
                mvc.perform(get("/api/" + catalog + "/1").header("Authorization", token(role)))
                        .andExpect(status().is(expected));
                mvc.perform(delete("/api/" + catalog + "/1").header("Authorization", token(role)))
                        .andExpect(status().is(expected));
                for (String method : new String[] {"POST", "PUT"}) {
                    String url = "/api/" + catalog + (method.equals("PUT") ? "/1" : "");
                    if (catalog.equals("places")) {
                        mvc.perform(
                                        request(
                                                        org.springframework.http.HttpMethod.valueOf(
                                                                method),
                                                        url)
                                                .header("Authorization", token(role))
                                                .contentType("application/json")
                                                .content(PLACE))
                                .andExpect(status().is(expected));
                    } else {
                        mvc.perform(
                                        multipart(url)
                                                .file(data(COACH))
                                                .with(
                                                        request -> {
                                                            request.setMethod(method);
                                                            return request;
                                                        })
                                                .header("Authorization", token(role)))
                                .andExpect(status().is(expected));
                    }
                }
            }
        }
        verifyNoInteractions(places, coaches);
    }

    @Test
    void permissionsAreServerDerived() throws Exception {
        for (String catalog : new String[] {"places", "coaches"}) {
            for (String role : new String[] {"ADMIN", "SUBSCRIBER"}) {
                mvc.perform(
                                get("/api/" + catalog + "/permissions")
                                        .header("Authorization", token(role)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.canManage").value(role.equals("ADMIN")));
            }
        }
    }

    @Test
    void adminCanCreateReadUpdateAndDeletePlace() throws Exception {
        when(places.create(any())).thenReturn(15L);
        mvc.perform(
                        post("/api/places")
                                .header("Authorization", token("ADMIN"))
                                .contentType("application/json")
                                .content(PLACE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(15));
        mvc.perform(get("/api/places/15").header("Authorization", token("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(
                        put("/api/places/15")
                                .header("Authorization", token("ADMIN"))
                                .contentType("application/json")
                                .content(PLACE))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/places/15").header("Authorization", token("ADMIN")))
                .andExpect(status().isNoContent());
        verify(places)
                .update(
                        eq(15L),
                        argThat(
                                place ->
                                        Boolean.FALSE.equals(place.getOutdoor())
                                                && place.getSubdistrict() == null));
        verify(places).deleteById(15L);
        verify(places).getForEditing(15L);
    }

    @Test
    void coachPhotoIsOptionalAndAdminCanPerformAllOperations() throws Exception {
        when(coaches.createCoach(any(), isNull())).thenReturn(22L);
        mvc.perform(
                        multipart("/api/coaches")
                                .file(data(COACH))
                                .header("Authorization", token("ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(22));
        mvc.perform(get("/api/coaches/22").header("Authorization", token("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(
                        multipart("/api/coaches/22")
                                .file(data(COACH))
                                .with(
                                        request -> {
                                            request.setMethod("PUT");
                                            return request;
                                        })
                                .header("Authorization", token("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/coaches/22").header("Authorization", token("ADMIN")))
                .andExpect(status().isOk());
        verify(coaches)
                .updateCoachById(
                        eq(22L),
                        argThat(coach -> coach.getSubscriberUsername().equals("@trainer")),
                        isNull());
        verify(coaches).deleteCoachById(22L);
        verify(coaches).getForEditing(22L);
    }

    @Test
    void invalidValuesNeverReachServices() throws Exception {
        for (String body :
                new String[] {
                    "{}",
                    PLACE.replace("SOVETSKYY", "ALL_DISTRICTS"),
                    PLACE.replace("51.65, 39.15", "NaN, 300"),
                    PLACE.replace("51.65, 39.15", ""),
                    PLACE.replace("\"coordinates\"", "\"webSite\"")
                }) {
            mvc.perform(
                            post("/api/places")
                                    .header("Authorization", token("ADMIN"))
                                    .contentType("application/json")
                                    .content(body))
                    .andExpect(status().isBadRequest());
        }
        for (String body :
                new String[] {
                    "{}",
                    COACH.replace("Футбол", "Invalid"),
                    COACH.replace("Мужчина", "Invalid"),
                    COACH.replace("\"age\":30", "\"age\":null"),
                    COACH.replace("@trainer", ""),
                    COACH.replace("\"yearsOfExperience\":5", "\"yearsOfExperience\":-1")
                }) {
            mvc.perform(
                            multipart("/api/coaches")
                                    .file(data(body))
                                    .header("Authorization", token("ADMIN")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(places, coaches);
    }

    @Test
    void missingRecordsReturn404() throws Exception {
        doThrow(new NotFoundException("missing")).when(places).deleteById(9L);
        doThrow(new NotFoundException("missing")).when(coaches).getForEditing(9L);
        mvc.perform(delete("/api/places/9").header("Authorization", token("ADMIN")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/coaches/9").header("Authorization", token("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void subscriberCanOnlySubmitWithRequiredPhotosAndAuthenticatedIdentity() throws Exception {
        String coach = """
                {"username":"@trainer","name":"Тренер","sportTypes":["YOGA","FITNESS"],
                 "description":"Занятия","age":30,"sex":"MALE","yearsOfExperience":5,
                 "education":"Спортивное","phoneNumber":"+79991234567","workPlaceIds":[],"otherWorkPlaces":"Зал, Мира 2"}
                """;
        String place = PLACE.replace("{", "{\"description\":\"Спорт\",");
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB), "jpg", bytes);
        var photo = new MockMultipartFile("photo", "photo.jpg", "image/jpeg", bytes.toByteArray());
        var invalidPhoto = new MockMultipartFile("photo", "photo.jpg", "image/jpeg", new byte[]{1, 2, 3});
        for (String value : List.of("null", "\"  \"")) {
            var incomplete = data(place.replace("\"51.65, 39.15\"", value));
            mvc.perform(multipart("/api/submissions/places").file(incomplete).file(photo).header("Authorization", token("SUBSCRIBER")))
                    .andExpect(status().isBadRequest());
        }
        for (String catalog : List.of("coaches", "places")) {
            String url = "/api/submissions/" + catalog;
            var body = data(catalog.equals("coaches") ? coach : place);
            mvc.perform(multipart(url + "/publish").file(body).file(photo).param("months", "120")
                            .header("Authorization", token("SUBSCRIBER"))).andExpect(status().isForbidden());
            mvc.perform(multipart(url + "/publish").file(body).file(photo).param("months", "120")
                            .header("Authorization", token("ADMIN"))).andExpect(status().isCreated());
            mvc.perform(multipart(url).file(body).file(photo)).andExpect(status().isUnauthorized());
            mvc.perform(multipart(url).file(body).header("Authorization", token("SUBSCRIBER"))).andExpect(status().isBadRequest());
            mvc.perform(multipart(url).file(body).file(invalidPhoto).header("Authorization", token("SUBSCRIBER"))).andExpect(status().isBadRequest());
            mvc.perform(multipart(url).file(body).file(photo).header("Authorization", token("SUBSCRIBER"))).andExpect(status().isAccepted());
        }
        mvc.perform(get("/api/submissions/coaches/reviews").header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/submissions/coaches/42").file(data(coach)).param("version", "3")
                        .header("Authorization", token("SUBSCRIBER"))).andExpect(status().isAccepted());
        verify(submissions).submitChanges(eq(10L), eq(42L), eq(3L), any(), isNull());
        verify(submissions).submitCoach(eq(10L), any(), any(byte[].class));
        verify(submissions).submitPlace(eq(10L), any(), any(byte[].class));
        verifyNoInteractions(coaches, places);
    }

    @Test
    void eventsUseJsonOnlyAndRejectUnsafeLinks() throws Exception {
        String event = """
                {"name":"Матч","description":"Вход свободный","district":"CENTRALNYY",
                 "placeName":"Стадион","address":"Мира 1","date":"2099-12-10","time":"18:30","link":"https://example.org"}
                """;
        String url = "/api/submissions/events";
        mvc.perform(post(url).contentType("application/json").content(event.replace("\"time\":\"18:30\",", ""))
                        .header("Authorization", token("SUBSCRIBER"))).andExpect(status().isBadRequest());
        mvc.perform(post(url).contentType("application/json").content(event).header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isAccepted());
        mvc.perform(post(url).contentType("application/json").content(event.replace("https:", "javascript:"))
                        .header("Authorization", token("SUBSCRIBER"))).andExpect(status().isBadRequest());
        mvc.perform(multipart(url).file(data(event)).header("Authorization", token("SUBSCRIBER")))
                .andExpect(status().isUnsupportedMediaType());
        verify(submissions).submitEvent(eq(10L), any());
    }

    private MockMultipartFile data(String json) {
        return new MockMultipartFile(
                "data", "data.json", "application/json", json.getBytes(StandardCharsets.UTF_8));
    }

    private String token(String role) {
        if (role.isEmpty()) return "";
        return "Bearer "
                + JWT.create()
                        .withSubject("10")
                        .withClaim("role", role)
                        .withExpiresAt(Instant.now().plusSeconds(60))
                        .sign(Algorithm.HMAC256("catalog-admin-tests-secret-at-least-32-bytes"));
    }

    @Configuration
    @EnableWebMvc
    @Import({CatalogSubmissionController.class, PlaceController.class, CoachController.class, GlobalExceptionHandler.class})
    static class Config {
        @Bean
        CatalogSubmissionService submissions() {
            return mock(CatalogSubmissionService.class);
        }

        @Bean
        PlaceService places() {
            return mock(PlaceService.class);
        }

        @Bean
        CoachService coaches() {
            return mock(CoachService.class);
        }
    }
}
