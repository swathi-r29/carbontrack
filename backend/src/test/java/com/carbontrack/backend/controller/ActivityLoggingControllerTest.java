package com.carbontrack.backend.controller;

import com.carbontrack.backend.dto.*;
import com.carbontrack.backend.service.ActivityLoggingService;
import com.carbontrack.backend.security.JwtAuthFilter;
import com.carbontrack.backend.security.UserDetailsServiceImpl;
import com.carbontrack.backend.security.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ActivityLoggingController.class)
class ActivityLoggingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ActivityLoggingService activityLoggingService;

    @MockBean
    private UserDetailsServiceImpl userDetailsService;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private com.carbontrack.backend.service.EmailService emailService;

    @MockBean
    private org.springframework.mail.javamail.JavaMailSender javaMailSender;

    @MockBean
    private com.carbontrack.backend.service.GeminiClientService geminiClientService;

    @Test
    @WithMockUser
    void whenValidTransportInput_thenReturns200() throws Exception {
        TransportLogRequest request = new TransportLogRequest();
        request.setTransportMode("car");
        request.setDistance(15.5);
        request.setLogDate(LocalDate.now());

        mockMvc.perform(post("/api/activity-logs/transport")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void whenInvalidTransportMode_thenReturns400() throws Exception {
        TransportLogRequest request = new TransportLogRequest();
        request.setTransportMode("");
        request.setDistance(15.5);
        request.setLogDate(LocalDate.now());

        mockMvc.perform(post("/api/activity-logs/transport")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    void whenNegativeDistance_thenReturns400() throws Exception {
        TransportLogRequest request = new TransportLogRequest();
        request.setTransportMode("car");
        request.setDistance(-1.0);
        request.setLogDate(LocalDate.now());

        mockMvc.perform(post("/api/activity-logs/transport")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    void whenValidElectricityInput_thenReturns200() throws Exception {
        ElectricityLogRequest request = new ElectricityLogRequest();
        request.setEnergySource("grid");
        request.setKwhConsumed(50.0);
        request.setLogDate(LocalDate.now());

        mockMvc.perform(post("/api/activity-logs/electricity")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void whenValidFoodInput_thenReturns200() throws Exception {
        FoodLogRequest request = new FoodLogRequest();
        request.setMealType("meat");
        request.setAmount(2.0);
        request.setUnit("servings");
        request.setLogDate(LocalDate.now());

        mockMvc.perform(post("/api/activity-logs/food")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void whenValidShoppingInput_thenReturns200() throws Exception {
        ShoppingLogRequest request = new ShoppingLogRequest();
        request.setProductCategory("clothing");
        request.setSpendAmount(150.0);
        request.setCurrency("USD");
        request.setLogDate(LocalDate.now());

        mockMvc.perform(post("/api/activity-logs/shopping")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void whenUpdateValidActivity_thenReturns200() throws Exception {
        ActivityLogRequest request = new ActivityLogRequest("transport", "bus", 12.0, "km", LocalDate.now());
        com.carbontrack.backend.entity.ActivityLog updated = new com.carbontrack.backend.entity.ActivityLog();
        updated.setId(10L);
        updated.setCalculatedEmissions(1.068);
        when(activityLoggingService.updateActivity(eq(10L), any(ActivityLogRequest.class))).thenReturn(updated);

        mockMvc.perform(put("/api/activity-logs/10")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void whenUpdateOrDeleteForbidden_thenReturns403() throws Exception {
        ActivityLogRequest request = new ActivityLogRequest("transport", "bus", 12.0, "km", LocalDate.now());
        when(activityLoggingService.updateActivity(eq(10L), any(ActivityLogRequest.class)))
                .thenThrow(new org.springframework.security.access.AccessDeniedException("Access denied"));
        doThrow(new org.springframework.security.access.AccessDeniedException("Access denied"))
                .when(activityLoggingService).deleteActivity(10L);

        mockMvc.perform(put("/api/activity-logs/10")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/activity-logs/10")
                .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void whenDeleteOwnedActivity_thenReturns204() throws Exception {
        mockMvc.perform(delete("/api/activity-logs/10")
                .with(csrf()))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser
    void whenDeleteMissingActivity_thenReturns404() throws Exception {
        doThrow(new com.carbontrack.backend.exception.ResourceNotFoundException("Activity log not found"))
                .when(activityLoggingService).deleteActivity(999L);

        mockMvc.perform(delete("/api/activity-logs/999")
                .with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    void whenCarpoolCarLogged_thenDividesDistanceAndPreservesNotes() throws Exception {
        TransportLogRequest request = new TransportLogRequest();
        request.setTransportMode("car_petrol");
        request.setDistance(100.0);
        request.setPassengers(4);
        request.setLogDate(LocalDate.now());
        request.setNotes("Office commute");

        org.mockito.ArgumentCaptor<ActivityLogRequest> captor = org.mockito.ArgumentCaptor.forClass(ActivityLogRequest.class);
        when(activityLoggingService.logActivity(captor.capture())).thenReturn(new com.carbontrack.backend.entity.ActivityLog());

        mockMvc.perform(post("/api/activity-logs/transport")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        ActivityLogRequest captured = captor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals(25.0, captured.getQuantity(), 0.0001);
        org.junit.jupiter.api.Assertions.assertTrue(captured.getNotes().contains("100.00 km / 4 passengers"));
    }

    @Test
    @WithMockUser
    void whenBusLoggedWithPassengers_thenDoesNotDividePassengerKmFactor() throws Exception {
        TransportLogRequest request = new TransportLogRequest();
        request.setTransportMode("bus");
        request.setDistance(100.0);
        request.setPassengers(4);
        request.setLogDate(LocalDate.now());

        org.mockito.ArgumentCaptor<ActivityLogRequest> captor = org.mockito.ArgumentCaptor.forClass(ActivityLogRequest.class);
        when(activityLoggingService.logActivity(captor.capture())).thenReturn(new com.carbontrack.backend.entity.ActivityLog());

        mockMvc.perform(post("/api/activity-logs/transport")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        org.junit.jupiter.api.Assertions.assertEquals(100.0, captor.getValue().getQuantity(), 0.0001);
    }

    @Test
    @WithMockUser
    void whenInvalidPassengers_thenReturns400() throws Exception {
        TransportLogRequest request = new TransportLogRequest();
        request.setTransportMode("car_petrol");
        request.setDistance(50.0);
        request.setPassengers(0);
        request.setLogDate(LocalDate.now());

        mockMvc.perform(post("/api/activity-logs/transport")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    void whenUnknownEmissionFactor_thenReturns400() throws Exception {
        TransportLogRequest request = new TransportLogRequest();
        request.setTransportMode("spaceshuttle");
        request.setDistance(50.0);
        request.setLogDate(LocalDate.now());

        when(activityLoggingService.logActivity(any(ActivityLogRequest.class)))
                .thenThrow(new IllegalArgumentException("No emission factor configured for activity 'spaceshuttle' with unit 'km'"));

        mockMvc.perform(post("/api/activity-logs/transport")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
