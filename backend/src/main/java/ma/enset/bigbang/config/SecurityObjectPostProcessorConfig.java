package ma.enset.bigbang.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Resolve Spring Security's generic post-processor for HTTP matcher construction. */
@Configuration(proxyBeanMethods = false)
class SecurityObjectPostProcessorConfig {
    @Bean
    static BeanFactoryPostProcessor primarySecurityObjectPostProcessor() {
        return factory -> factory.getBeanDefinition("objectPostProcessor").setPrimary(true);
    }
}
