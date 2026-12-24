package `in`.campusone.app.util

import org.junit.Assert.assertTrue
import org.junit.Test

class StudyFileAndPdfHelperTest {

    @Test
    fun validateFileSize_acceptsExactlyTenMegabytes() {
        assertTrue(StudyFileAndPdfHelper.validateFileSize(MAX_FILE_SIZE_BYTES).isSuccess)
    }

    @Test
    fun validateFileSize_rejectsOneByteOverTenMegabytes() {
        assertTrue(StudyFileAndPdfHelper.validateFileSize(MAX_FILE_SIZE_BYTES + 1).isFailure)
    }

    @Test
    fun compressedImageLimit_isBelowUploadLimit() {
        assertTrue(COMPRESSED_IMAGE_MAX_BYTES < MAX_FILE_SIZE_BYTES)
    }
}
