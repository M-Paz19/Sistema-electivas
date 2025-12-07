package com.unicauca.fiet.sistema_electivas.integracion.google;


import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.api.services.forms.v1.Forms;
import com.google.api.services.forms.v1.model.*;


import com.google.auth.oauth2.GoogleCredentials;
import com.unicauca.fiet.sistema_electivas.common.exception.GoogleFormsException;
import com.unicauca.fiet.sistema_electivas.electiva.model.Electiva;
import com.unicauca.fiet.sistema_electivas.periodo_academico.model.PeriodoAcademico;
import com.unicauca.fiet.sistema_electivas.periodo_academico.model.RespuestasFormulario;
import com.unicauca.fiet.sistema_electivas.programa.model.Programa;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.*;
import java.util.stream.Collectors;
import java.net.URL;


/**
 * Cliente para la integración con la API de Google Forms.
 *
 * <p>Permite crear, consultar y cerrar formularios de Google Forms desde el sistema académico.
 * Su función principal es abstraer la comunicación con la API de Google, proporcionando
 * operaciones de alto nivel reutilizables por los servicios del dominio {@code periodoacademico}.</p>
 *
 * <p>Acciones soportadas:
 * <ul>
 * <li>Creación dinámica de formularios de preinscripción de electivas.</li>
 * <li>Consulta y conversión de respuestas recibidas en estructuras manipulables.</li>
 * <li>Cierre de formularios una vez finalizado el período de inscripción.</li>
 * </ul>
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GoogleFormsClient {
    /** Cliente oficial de la API de Google Forms, inyectado mediante configuración de seguridad OAuth. */
    private final Forms formsService;
    private final GoogleCredentials serviceAccountCredential;


    private final String appsScriptUrl = "https://script.google.com/macros/s/AKfycbxHLdermCV3_MKZKSJ6g5j_55o8-D11lj0vR05tTZf80I_qCDrzLE70kk3eneSt4TUb0w/exec";

    private final ObjectMapper objectMapper = new ObjectMapper();
    // --------------------------------------------------------
    // MÉTODOS PRINCIPALES DE INTEGRACIÓN
    // --------------------------------------------------------

    /**
     * Obtiene todas las respuestas enviadas a un formulario de Google Forms y las devuelve como respuesta.
     *
     * <p>Acciones realizadas:
     * <ul>
     * <li>Consulta la API de Google Forms para obtener las respuestas.</li>
     * <li>Mapea cada respuesta a una entidad {@link RespuestasFormulario}.</li>
     * <li>Devuelve todas las respuestas en la base de datos asociadas al período correspondiente.</li>
     * </ul>
     *
     * @param formId  ID del formulario de Google Forms.
     * @throws RuntimeException Si ocurre un error al obtener o procesar las respuestas.
     */
    public List<Map<String, String>> obtenerRespuestas(String formId) {
        try {
            //  Obtener estructura del formulario
            Form form = formsService.forms().get(formId).execute();

            //  Construir mapa de questionId -> título de la pregunta
            Map<String, String> mapaPreguntas = new HashMap<>();
            for (Item item : form.getItems()) {
                if (item.getQuestionItem() != null && item.getQuestionItem().getQuestion() != null) {
                    mapaPreguntas.put(item.getQuestionItem().getQuestion().getQuestionId(), item.getTitle());
                }
            }
            // LISTA FINAL COMPLETA
            List<Map<String, String>> respuestasTotales = new ArrayList<>();

            // ------ PAGINACIÓN ------
            String nextPageToken = null;
            //  Obtener respuestas
            do {
                ListFormResponsesResponse response =
                        formsService.forms()
                                .responses()
                                .list(formId)
                                .setPageToken(nextPageToken) // <--- clave
                                .execute();

                if (response.getResponses() != null) {
                    for (FormResponse fr : response.getResponses()) {
                        respuestasTotales.add(convertirAmapa(fr, mapaPreguntas));
                    }
                }

                nextPageToken = response.getNextPageToken(); // <--- ¿hay más páginas?

            } while (nextPageToken != null);

            return respuestasTotales;

        } catch (IOException e) {
            throw new GoogleFormsException("Error al obtener respuestas del formulario", e);
        }
    }


    /**
     * Convierte una respuesta completa de la API de Google Forms a un mapa llave-valor.
     *
     * <p>El mapa resultante contiene como clave el identificador de la pregunta y como valor
     * el texto respondido por el estudiante.</p>
     *
     * @param fr objeto {@link FormResponse} obtenido de la API de Google Forms.
     * @return mapa con las preguntas y respuestas textuales.
     */
    private Map<String, String> convertirAmapa(FormResponse fr, Map<String, String> mapaPreguntas) {
        Map<String, String> mapa = new HashMap<>();

        if (fr.getAnswers() != null) {
            fr.getAnswers().forEach((questionId, answer) -> {
                String pregunta = mapaPreguntas.get(questionId);

                // CORRECCIÓN: Validación defensiva para evitar IndexOutOfBoundsException
                String respuestaTexto = "";
                if (answer.getTextAnswers() != null
                        && answer.getTextAnswers().getAnswers() != null
                        && !answer.getTextAnswers().getAnswers().isEmpty()) {

                    respuestaTexto = answer.getTextAnswers().getAnswers().get(0).getValue();
                }

                // Solo agregamos si tenemos la pregunta mapeada
                if (pregunta != null) {
                    mapa.put(pregunta, respuestaTexto);
                }
            });
        }

        // 👇 Agregamos la fecha real del envío del formulario
        mapa.put("timestampRespuesta", fr.getLastSubmittedTime());

        // Agregamos el email si está disponible (a veces viene fuera de las respuestas si se recolecta automáticamente)
        if (fr.getRespondentEmail() != null) {
            // Usamos la clave que espera tu parser: "Correo institucional"
            // OJO: Si ya existe una pregunta con este nombre, esto podría sobrescribirla o duplicarla
            // Es mejor verificar si ya vino en las respuestas.
            mapa.putIfAbsent("Correo institucional", fr.getRespondentEmail());
        }

        return mapa;
    }

    public Map<String, Object> generarFormulario(
            PeriodoAcademico periodo,
            List<Programa> programas,
            Map<Long, List<Electiva>> electivasPorPrograma
    ) {
        try {
            Map<Long, List<String>> electivasMap = new HashMap<>();
            for (var entry : electivasPorPrograma.entrySet()) {
                electivasMap.put(
                        entry.getKey(),
                        entry.getValue().stream().map(Electiva::getNombre).toList()
                );
            }

            // JSON correcto para WebApp
            Map<String, Object> payload = Map.of(
                    "periodo", periodo.getSemestre(),
                    "programas", programas.stream().map(p -> Map.of(
                            "id", p.getId(),
                            "nombre", p.getNombre(),
                            "opciones", periodo.getOpcionesPorPrograma().get(p.getId())
                    )).toList(),
                    "electivas", electivasMap
            );

            HttpURLConnection con = (HttpURLConnection) new URL(appsScriptUrl).openConnection();
            con.setRequestMethod("POST");
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");

            try (OutputStream os = con.getOutputStream()) {
                os.write(objectMapper.writeValueAsBytes(payload));
            }

            int status = con.getResponseCode();

            if (status >= 400) {
                String errorBody = new BufferedReader(new InputStreamReader(con.getErrorStream()))
                        .lines().collect(Collectors.joining());
                throw new RuntimeException("Error HTTP " + status + ": " + errorBody);
            }

            String response = new BufferedReader(new InputStreamReader(con.getInputStream()))
                    .lines().collect(Collectors.joining());

            System.out.println("🔵 RESPUESTA DE APPS SCRIPT: " + response);
            Map<String, Object> result = objectMapper.readValue(response, Map.class);

            System.out.println("🟢 MAP COMPLETO RECIBIDO: " + result);

            return result;
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Error llamando a la WebApp de Google Apps Script", e);
        }
    }

    /**
     * Cierra un formulario de Google Forms para que deje de aceptar respuestas.
     *
     * <p>Utiliza el método {@code forms.setPublishSettings} para actualizar
     * la configuración de publicación del formulario.</p>
     *
     * @param formId ID del formulario de Google Forms.
     */
    public void cerrarFormulario(String formId) {
        try {
            // Crear el estado de publicación
            PublishState publishState = new PublishState()
                    .setIsPublished(true).setIsAcceptingResponses(false); // Sigue visible, pero no acepta respuestas

            // Crear el objeto de configuración de publicación
            PublishSettings publishSettings = new PublishSettings()
                    .setPublishState(publishState);
            // Construir la solicitud
            SetPublishSettingsRequest request = new SetPublishSettingsRequest()
                    .setPublishSettings(publishSettings);

            // Ejecutar la llamada a la API
            formsService.forms().setPublishSettings(formId, request).execute();

            log.info("Formulario [{}] cerrado correctamente. Ya no acepta respuestas.", formId);
        } catch (Exception e) {
            // 🔥 1. Imprimir el mensaje base
            log.error("❌ Error al comunicarse con Google Forms: {}", e.getMessage());

            // 🔥 2. Imprimir todo el cuerpo de respuesta de la API (si es un HttpResponseException)
            if (e instanceof com.google.api.client.http.HttpResponseException httpError) {
                log.error("❌ Código HTTP: {}", httpError.getStatusCode());
                log.error("❌ Respuesta API: {}", httpError.getContent());
            }

            // 🔥 3. Lanzar tu excepción como antes
            throw new GoogleFormsException("Error al comunicarse con Google Forms: " + e.getMessage(), e);
        }
    }



}