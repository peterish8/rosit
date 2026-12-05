package com.peterish8.rosit.data

import android.net.Uri
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ShareImportUriPolicyTest {
    private val packageName = "com.peterish8.rosit"

    @Test fun rejectsExternalFileUris() {
        assertFalse(ShareImportCoordinator.isAllowedExternalUri(Uri.parse("file:///data/user/0/$packageName/files/private.jpg"), packageName))
    }

    @Test fun rejectsOwnProviderAndFileProviderAuthorities() {
        assertFalse(ShareImportCoordinator.isAllowedExternalUri(Uri.parse("content://$packageName/private/1"), packageName))
        assertFalse(ShareImportCoordinator.isAllowedExternalUri(Uri.parse("content://$packageName.fileprovider/private.jpg"), packageName))
    }

    @Test fun permitsOtherAppsContentUrisForResolverGrantValidation() {
        assertTrue(ShareImportCoordinator.isAllowedExternalUri(Uri.parse("content://com.android.providers.media.documents/document/image%3A12"), packageName))
    }
}
