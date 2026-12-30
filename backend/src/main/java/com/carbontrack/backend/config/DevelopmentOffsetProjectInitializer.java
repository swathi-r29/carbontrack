package com.carbontrack.backend.config;

import com.carbontrack.backend.entity.OffsetProject;
import com.carbontrack.backend.repository.OffsetProjectRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Idempotently seeds estimated demonstration offset projects when missing.
 * Every seeded entry is explicitly marked ESTIMATED_DEMO — never a verified
 * third-party carbon credit registry listing.
 */
@Component
@Profile("!test")
public class DevelopmentOffsetProjectInitializer implements ApplicationRunner {

    private final OffsetProjectRepository projectRepository;

    public DevelopmentOffsetProjectInitializer(OffsetProjectRepository projectRepository) {
        this.projectRepository = projectRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<OffsetProject> defaults = List.of(
                new OffsetProject(null, "proj_reforest",
                        "Western Ghats Native Reforestation (Demo)",
                        "Karnataka & Kerala, India",
                        "Reforestation",
                        "Trees",
                        50.0, 250, 0.0, "ESTIMATED_DEMO",
                        "Illustrative native reforestation corridor pledge model. Values are estimated for academic simulation only.",
                        "trees", true),
                new OffsetProject(null, "proj_solar",
                        "Rajasthan Village Solar Microgrids (Demo)",
                        "Thar Desert, Rajasthan, India",
                        "Renewable Solar",
                        "Solar Units",
                        100.0, 400, 0.0, "ESTIMATED_DEMO",
                        "Illustrative decentralized rural solar microgrid pledge model. Values are estimated for academic simulation only.",
                        "sun", true),
                new OffsetProject(null, "proj_mangrove",
                        "Sundarbans Coastal Mangrove Restoration (Demo)",
                        "West Bengal, India",
                        "Blue Carbon",
                        "Mangroves",
                        35.0, 150, 0.0, "ESTIMATED_DEMO",
                        "Illustrative coastal mangrove restoration pledge model. Values are estimated for academic simulation only.",
                        "waves", true),
                new OffsetProject(null, "proj_wind",
                        "Muppandal Wind Energy Grid (Demo)",
                        "Kanyakumari, Tamil Nadu, India",
                        "Wind Energy",
                        "MWh Credits",
                        150.0, 500, 0.0, "ESTIMATED_DEMO",
                        "Illustrative wind corridor generation pledge model. Values are estimated for academic simulation only.",
                        "wind", true),
                new OffsetProject(null, "proj_water",
                        "Rural Clean Water Filtration (Demo)",
                        "Maharashtra & MP, India",
                        "Community Health",
                        "Water Filters",
                        45.0, 200, 0.0, "ESTIMATED_DEMO",
                        "Illustrative gravity water filtration pledge model. Values are estimated for academic simulation only.",
                        "droplets", true)
        );

        for (OffsetProject project : defaults) {
            if (projectRepository.findByCode(project.getCode()).isEmpty()) {
                projectRepository.save(project);
            }
        }
    }
}
