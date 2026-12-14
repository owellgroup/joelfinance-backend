package com.joelfinance.repositories;

import com.joelfinance.entities.ApplicationSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationSettingRepository extends JpaRepository<ApplicationSetting, UUID> {
    List<ApplicationSetting> findByUser_Id(UUID userId);
    Optional<ApplicationSetting> findByUser_IdAndSettingKey(UUID userId, String settingKey);
}
