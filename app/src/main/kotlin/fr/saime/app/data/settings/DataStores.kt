package fr.saime.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.KSerializer

/** Un fichier corrompu est remplacé par [default]. Un seul DataStore par fichier et par processus. */
fun <T : Any> jsonDataStore(
    file: File,
    serializer: KSerializer<T>,
    default: () -> T,
    scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
): DataStore<T?> = DataStoreFactory.create(
    serializer = JsonFileSerializer(serializer),
    corruptionHandler = ReplaceFileCorruptionHandler { default() },
    scope = scope,
    produceFile = { file },
)
