package com.linlituan.saas.tenant;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@Configuration
@EnableJpaRepositories(basePackages = "com.linlituan.saas", repositoryBaseClass = TenantAwareRepository.class)
public class TenantRepositoryConfiguration {
}
