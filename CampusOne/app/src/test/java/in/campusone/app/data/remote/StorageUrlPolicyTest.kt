package `in`.campusone.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageUrlPolicyTest {
    private val storageBase = "https://demo.supabase.co/storage/v1"
    private val workerBase = "https://worker.example"

    @Test fun classifiesPublicAndAuthenticatedObjects() {
        val public = StorageUrlPolicy.classify(
            "https://demo.supabase.co/storage/v1/object/public/study-resources/notices/u/photo.jpg",
            storageBase,
            workerBase
        )
        assertEquals(
            StorageUrlTarget.StorageObject("study-resources", "notices/u/photo.jpg"),
            public
        )

        val authenticated = StorageUrlPolicy.classify(
            "https://demo.supabase.co/storage/v1/object/authenticated/study-resources/resources/a.pdf",
            storageBase,
            workerBase
        )
        assertEquals(
            StorageUrlTarget.StorageObject("study-resources", "resources/a.pdf"),
            authenticated
        )
    }

    @Test fun acceptsExistingSignedUrl() {
        val url = "https://demo.supabase.co/storage/v1/object/sign/study-resources/a.pdf?token=x"
        assertEquals(StorageUrlTarget.AlreadySigned(url), StorageUrlPolicy.classify(url, storageBase, workerBase))
    }

    @Test fun identifiesWorkerUrls() {
        val url = "$workerBase/v1/objects/abc/download"
        assertEquals(StorageUrlTarget.Worker, StorageUrlPolicy.classify(url, storageBase, workerBase))
    }

    @Test fun rejectsForeignHostsAndUnknownPaths() {
        assertEquals(
            StorageUrlTarget.Rejected,
            StorageUrlPolicy.classify(
                "https://evil.example/storage/v1/object/authenticated/study-resources/a.pdf",
                storageBase,
                workerBase
            )
        )
        assertEquals(
            StorageUrlTarget.Rejected,
            StorageUrlPolicy.classify("https://demo.supabase.co/storage/v1/other/a", storageBase, workerBase)
        )
        assertEquals(
            StorageUrlTarget.Rejected,
            StorageUrlPolicy.classify("not a url", storageBase, workerBase)
        )
    }

    @Test fun enforcesExpiryBounds() {
        assertFalse(StorageUrlPolicy.isValidExpiry(59))
        assertTrue(StorageUrlPolicy.isValidExpiry(60))
        assertTrue(StorageUrlPolicy.isValidExpiry(3600))
        assertTrue(StorageUrlPolicy.isValidExpiry(86_400))
        assertFalse(StorageUrlPolicy.isValidExpiry(86_401))
    }
}
