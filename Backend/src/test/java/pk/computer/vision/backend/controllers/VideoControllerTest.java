package pk.computer.vision.backend.controllers;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.FileSystemUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
public class VideoControllerTest {

    private MockMvc mockMvc;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @InjectMocks
    private VideoController videoController;

    private static final String UPLOAD_DIR = "uploads/videos/";

    @BeforeEach
    void setUp() throws IOException {
        mockMvc = MockMvcBuilders.standaloneSetup(videoController).build();
        Files.createDirectories(Paths.get(UPLOAD_DIR));
    }

    @AfterEach
    void tearDown() throws IOException {
        FileSystemUtils.deleteRecursively(Paths.get("uploads"));
    }

    @Test
    void registerSession_ShouldReturnUUID() throws Exception {
        mockMvc.perform(get("/api/camera/hello"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern(
                        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")));
    }

    @Test
    void uploadVideo_WhenEmptyFile_ShouldReturnBadRequest() throws Exception {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "test.mp4", "video/mp4", new byte[0]);

        mockMvc.perform(multipart("/api/camera/upload/session-123")
                        .file(emptyFile))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadVideo_WhenValidFile_ShouldSaveAndSendToKafkaWithTimestamp() throws Exception {
        MockMultipartFile validFile = new MockMultipartFile("file", "test.mp4", "video/mp4", "dummy-content".getBytes());

        mockMvc.perform(multipart("/api/camera/upload/session-123")
                        .file(validFile))
                .andExpect(status().isOk());

        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate, times(1)).send(eq("video_uploads"), messageCaptor.capture());
        String payload = messageCaptor.getValue();
        assertTrue(payload.contains("\"session_id\":\"session-123\""));
        assertTrue(payload.contains("\"uploaded_at\":"));
    }

    @Test
    void getActiveCameras_ShouldReturnMapOfActiveSessionsAndIgnoreAlertVideos() throws Exception {
        File file1 = new File(UPLOAD_DIR + "session1_1000000000.mp4");
        file1.createNewFile();
        file1.setLastModified(System.currentTimeMillis());

        File alertFile = new File(UPLOAD_DIR + "session1_1000000001_alert.mp4");
        alertFile.createNewFile();
        alertFile.setLastModified(System.currentTimeMillis() + 1000);

        File file2 = new File(UPLOAD_DIR + "session2_1000000000.mp4");
        file2.createNewFile();
        file2.setLastModified(System.currentTimeMillis() - 30000);

        mockMvc.perform(get("/api/camera/active-cameras"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session1").value("session1_1000000000.mp4"))
                .andExpect(jsonPath("$.session2").doesNotExist());
    }

    @Test
    void getLatestVideo_WhenNoFiles_ShouldReturnNotFound() throws Exception {
        mockMvc.perform(get("/api/camera/latest"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getLatestVideo_WhenFilesExist_ShouldReturnLatestFileName() throws Exception {
        File file1 = new File(UPLOAD_DIR + "session1_1000.mp4");
        file1.createNewFile();
        file1.setLastModified(System.currentTimeMillis() - 10000);

        File file2 = new File(UPLOAD_DIR + "session2_2000.mp4");
        file2.createNewFile();
        file2.setLastModified(System.currentTimeMillis());

        mockMvc.perform(get("/api/camera/latest"))
                .andExpect(status().isOk())
                .andExpect(content().string("session2_2000.mp4"));
    }

    @Test
    void streamVideo_WhenFileExists_ShouldReturnVideo() throws Exception {
        String fileName = "stream_test.mp4";
        Path filePath = Paths.get(UPLOAD_DIR + fileName);
        Files.write(filePath, "dummy-video-content".getBytes());

        mockMvc.perform(get("/api/camera/stream/" + fileName))
                .andExpect(status().isOk())
                .andExpect(content().contentType("video/mp4"));
    }

    @Test
    void streamVideo_WhenFileDoesNotExist_ShouldReturnNotFound() throws Exception {
        mockMvc.perform(get("/api/camera/stream/nonexistent.mp4"))
                .andExpect(status().isNotFound());
    }

    @Test
    void streamVideo_WhenPathTraversal_ShouldReturnBadRequest() throws Exception {
        mockMvc.perform(get("/api/camera/stream/..secret.mp4"))
                .andExpect(status().isBadRequest());
    }
}
