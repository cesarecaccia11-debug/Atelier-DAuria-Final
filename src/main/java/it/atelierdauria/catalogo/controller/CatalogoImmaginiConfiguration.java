package it.atelierdauria.catalogo.controller;

import it.atelierdauria.catalogo.service.CatalogoImmaginiStorage;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CatalogoImmaginiConfiguration implements WebMvcConfigurer {
    private final CatalogoImmaginiStorage storage;

    public CatalogoImmaginiConfiguration(CatalogoImmaginiStorage storage) {
        this.storage = storage;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = storage.directory().toUri().toString();
        if (!location.endsWith("/")) location += "/";
        registry.addResourceHandler("/catalogo-images/**").addResourceLocations(location);
    }
}
