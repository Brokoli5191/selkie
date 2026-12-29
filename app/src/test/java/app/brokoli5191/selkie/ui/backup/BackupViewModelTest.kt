package app.brokoli5191.selkie.ui.backup

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import app.brokoli5191.selkie.backup.BackupContent
import app.brokoli5191.selkie.backup.BackupDocuments
import app.brokoli5191.selkie.backup.BackupFile
import app.brokoli5191.selkie.backup.BackupPart
import app.brokoli5191.selkie.backup.BackupSummary
import app.brokoli5191.selkie.backup.BackupTest
import app.brokoli5191.selkie.storage.FakeSdCard
import app.brokoli5191.selkie.storage.ShadowDocumentsProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.robolectric.annotation.Config

@Config(shadows = [ShadowDocumentsProvider::class])
class BackupViewModelTest : BackupTest() {
    private val place by lazy { FakeSdCard.insert(folder.newFolder("place")) }
    private val documents = BackupDocuments(context.contentResolver, BackupFile(iterations = 10))
    private val kept = SavedStateHandle()
    private val viewModel by lazy { viewModelWith(kept) }

    private fun viewModelWith(kept: SavedStateHandle) =
        BackupViewModel(CoroutineScope(Dispatchers.Default), backups, documents, kept)

    /** After Android has ended the app, because it has needed the memory for the picker. */
    private fun restarted() =
        viewModelWith(SavedStateHandle(kept.keys().associateWith { kept.get<Any>(it) }))

    private fun newDocument(): Uri = place.newDocument("a.selkie")

    @Test
    fun `counts what there is to save`() = runTest {
        viewModel.count()
        val empty = viewModel.state.first { it.summary != null }.summary!!
        assertEquals(BackupSummary(), empty)

        fillPhone()
        viewModel.count()
        val full = viewModel.state.first { it.summary != empty }.summary
        assertEquals(
            BackupSummary(
                templates = 2,
                shortcuts = 2,
                links = 2,
                downloads = 1,
                archived = 2,
                websites = 1,
            ),
            full,
        )
    }

    @Test
    fun `saves what was chosen where somebody wants it`() = runTest {
        fillPhone()
        val document = newDocument()

        viewModel.prepare(setOf(BackupPart.Links, BackupPart.Logins), "password")
        assertEquals(SavingResult.Saved, viewModel.saveTo(document))

        val locked = documents.read(document) as BackupContent.Locked
        val saved = (locked.open("password") as BackupContent.Open).backup
        assertEquals(setOf(BackupPart.Links, BackupPart.Logins), saved.parts)
        assertEquals(listOf("id"), saved.logins!!.cookies.map { it.name })
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun `saves what was chosen although Android has ended Selkie in the meantime`() = runTest {
        fillPhone()
        val document = newDocument()

        viewModel.prepare(setOf(BackupPart.Links, BackupPart.Commands), password = null)
        assertEquals(SavingResult.Saved, restarted().saveTo(document))

        val saved = (documents.read(document) as BackupContent.Open).backup
        assertEquals(setOf(BackupPart.Links, BackupPart.Commands), saved.parts)
    }

    // The password is gone, and a backup without one would be a surprise.
    @Test
    fun `saves nothing if Android has ended Selkie and the password is gone`() = runTest {
        fillPhone()
        val document = newDocument()

        viewModel.prepare(setOf(BackupPart.Links, BackupPart.Logins), "a secret")
        val written = kept.keys().map { kept.get<Any>(it).toString() }
        assertFalse(written.any { "secret" in it })

        assertEquals(SavingResult.PasswordGone, restarted().saveTo(document))
        assertEquals(emptySet<String>(), place.paths())
    }

    @Test
    fun `says so if a backup cannot be saved`() = runTest {
        val document = newDocument()
        place.redirect = { folder.root.resolve("missing/${it.name}") }

        viewModel.prepare(setOf(BackupPart.Links), password = null)

        assertEquals(SavingResult.Failed, viewModel.saveTo(document))
        assertFalse(viewModel.state.value.isSaving)
    }
}
