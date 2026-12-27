package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.GigImportRequest;
import com.example.backendgigsapp.dto.GigImportResponse;
import com.example.backendgigsapp.entity.GigsEntity;
import com.example.backendgigsapp.repository.GigsRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

/** Adds the gigs of a file in one go, or none of them, and cancels it on request. */
@Service
public class GigImportService {

    private final GigsService gigsService;
    private final GigsRepository gigsRepo;
    private final UserCacheService userCacheService;
    private final JdbcClient jdbcClient;
    private final TransactionTemplate transaction;

    public GigImportService(GigsService gigsService, GigsRepository gigsRepo, UserCacheService userCacheService,
                            JdbcClient jdbcClient, TransactionTemplate transaction) {
        this.gigsService = gigsService;
        this.gigsRepo = gigsRepo;
        this.userCacheService = userCacheService;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
    }

    public GigImportResponse importGigs(GigImportRequest request, UUID userId) {
        transaction.executeWithoutResult(status -> {
            int created = jdbcClient.sql("insert into gig_imports (user_id, id) values (:userId, :id) on conflict do nothing")
                    .param("userId", userId).param("id", request.id()).update();
            // Otherwise the same import was already saved: its answer was lost.
            if (created == 1) {
                gigsService.create(request.gigs(), userId, request.id());
            }
        });
        userCacheService.evictUser(userId);
        return new GigImportResponse(request.id(), gigsRepo.countByUserIdAndImportId(userId, request.id()));
    }

    /** Deletes the gigs that are left from the import. Nothing happens if it is unknown. */
    public void cancel(UUID importId, UUID userId) {
        transaction.executeWithoutResult(status -> {
            List<GigsEntity> gigs = gigsRepo.findByUserIdAndImportId(userId, importId);
            gigsService.delete(gigs);
            jdbcClient.sql("delete from gig_imports where user_id = :userId and id = :id")
                    .param("userId", userId).param("id", importId).update();
        });
        userCacheService.evictUser(userId);
    }
}
