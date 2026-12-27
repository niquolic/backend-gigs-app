package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.GigImportRequest;
import com.example.backendgigsapp.dto.GigImportResponse;
import com.example.backendgigsapp.dto.GigRequest;
import com.example.backendgigsapp.dto.GigResponse;
import com.example.backendgigsapp.service.GigImportService;
import com.example.backendgigsapp.service.GigsService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
public class GigsController {

    private final GigsService gigsService;
    private final GigImportService gigImportService;

    public GigsController(GigsService gigsService, GigImportService gigImportService) {
        this.gigsService = gigsService;
        this.gigImportService = gigImportService;
    }

    @GetMapping("/getGigsByUserId")
    public List<GigResponse> getGigsByUserId(@AuthenticationPrincipal UUID userId) {
        return gigsService.getGigsByUserId(userId);
    }

    @PostMapping("/addGigToList")
    public ResponseEntity<GigResponse> addGigToList(
            @Valid @RequestBody GigRequest request,
            @AuthenticationPrincipal UUID userId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gigsService.addGig(request, userId));
    }

    @DeleteMapping("/deleteGig")
    public ResponseEntity<Void> deleteGig(@RequestParam String id, @AuthenticationPrincipal UUID userId) {
        gigsService.deleteGig(id, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/gigs/import")
    public GigImportResponse importGigs(
            @Valid @RequestBody GigImportRequest request,
            @AuthenticationPrincipal UUID userId) {
        return gigImportService.importGigs(request, userId);
    }

    @DeleteMapping("/gigs/import")
    public ResponseEntity<Void> cancelImport(@RequestParam UUID id, @AuthenticationPrincipal UUID userId) {
        gigImportService.cancel(id, userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/getGigById")
    public GigResponse getGigById(@RequestParam String id, @AuthenticationPrincipal UUID userId) {
        return gigsService.getGigById(id, userId);
    }

    @PostMapping("/editGig")
    public GigResponse editGig(@Valid @RequestBody GigRequest request, @AuthenticationPrincipal UUID userId) {
        return gigsService.editGig(request, userId);
    }
}
