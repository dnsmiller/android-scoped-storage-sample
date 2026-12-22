package com.sample.scoped_storage.modules.file_picker.data

import android.net.Uri
import com.sample.scoped_storage.modules.file_picker.domain.DocumentFile
import com.sample.scoped_storage.modules.file_picker.domain.PickedMedia

interface FilePickerGateway {
    suspend fun openDocument(uri: Uri): DocumentFile?
    suspend fun openPickedMedia(uri: Uri): PickedMedia?
    suspend fun renameDocument(uri: Uri, documentName: String): Uri?
    suspend fun removeDocument(uri: Uri): Boolean
}
