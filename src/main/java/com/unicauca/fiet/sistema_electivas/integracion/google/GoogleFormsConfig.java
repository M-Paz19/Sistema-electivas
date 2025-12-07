package com.unicauca.fiet.sistema_electivas.integracion.google;


import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.api.services.forms.v1.Forms;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.ServiceAccountCredentials;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;


import java.io.FileInputStream;
import java.io.IOException;
import java.util.List;
/**
 * Configuración de autenticación y cliente de Google Forms.
 *
 * <p>Esta clase define un {@link Forms} bean autenticado que permite a la aplicación
 * interactuar con la API de Google Forms y Google Drive utilizando OAuth 2.0.</p>
 *
 * <p>Acciones realizadas:
 * <ul>
 *   <li>Carga el archivo de credenciales <b>client_secret.json</b> desde el classpath.</li>
 *   <li>Configura el flujo de autorización OAuth2 para obtener el token de acceso.</li>
 *   <li>Levanta un servidor local para completar el flujo de autenticación.</li>
 *   <li>Devuelve un cliente {@link Forms} completamente autenticado para uso de la aplicación.</li>
 * </ul>
 * </p>
 *
 * <p>Este bean se inyecta automáticamente en componentes como {@link GoogleFormsClient}
 * mediante Spring Dependency Injection.</p>
 *
 * @author Juan
 * @since 1.0
 */
@Configuration
public class GoogleFormsConfig {

    private static final String APPLICATION_NAME = "Sistema Electivas";

    /**
     * Carga las credenciales de la Service Account desde el archivo JSON.
     */
    @Bean
    public ServiceAccountCredentials serviceAccountCredentials() throws IOException {
        return (ServiceAccountCredentials) ServiceAccountCredentials
                .fromStream(new FileInputStream("src/main/resources/brave-tea-462219-f9-1772915d7623.json"))
                .createScoped(List.of(
                        "https://www.googleapis.com/auth/script.projects",
                        "https://www.googleapis.com/auth/script.deployments",
                        "https://www.googleapis.com/auth/script.external_request",
                        "https://www.googleapis.com/auth/forms",
                        "https://www.googleapis.com/auth/drive"
                ));
    }


    /**
     * Crea el cliente de la API de Google Forms usando la Service Account.
     */
    @Bean
    public Forms googleFormsService(ServiceAccountCredentials credentials) throws Exception {
        return new Forms.Builder(
                GoogleNetHttpTransport.newTrustedTransport(),
                JacksonFactory.getDefaultInstance(),
                new HttpCredentialsAdapter(credentials)   // 🔥 Adaptación correcta
        ).setApplicationName(APPLICATION_NAME).build();
    }

}
