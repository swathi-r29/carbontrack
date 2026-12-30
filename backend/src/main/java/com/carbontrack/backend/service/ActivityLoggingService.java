package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.ActivityLogRequest;
import com.carbontrack.backend.entity.ActivityLog;
import java.util.List;

public interface ActivityLoggingService {
    ActivityLog logActivity(ActivityLogRequest request);

    ActivityLog updateActivity(Long id, ActivityLogRequest request);

    void deleteActivity(Long id);

    List<ActivityLog> getLogsForCurrentUser();
}
