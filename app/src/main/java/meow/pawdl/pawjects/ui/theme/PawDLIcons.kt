package meow.pawdl.pawjects.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Centralized icon registry for PawDL so icon usages are tracked in one place
 * and stay consistent across tabs, headers, and Settings sub-pages.
 */
object PawDLIcons {
    // Navigation
    val HomeSelected: ImageVector = Icons.Rounded.Home
    val HomeUnselected: ImageVector = Icons.Outlined.Home
    val BrowserSelected: ImageVector = Icons.Rounded.Public
    val BrowserUnselected: ImageVector = Icons.Outlined.Public
    val QueueSelected: ImageVector = Icons.Rounded.Download
    val QueueUnselected: ImageVector = Icons.Outlined.Download
    val SettingsSelected: ImageVector = Icons.Rounded.Settings
    val SettingsUnselected: ImageVector = Icons.Outlined.Settings
    val ArrowBack: ImageVector = Icons.AutoMirrored.Rounded.ArrowBack

    // Settings hub categories
    val Battery: ImageVector = Icons.Rounded.Bolt
    val General: ImageVector = Icons.Rounded.Settings
    val Directory: ImageVector = Icons.Rounded.Folder
    val DirectoryOpen: ImageVector = Icons.Rounded.FolderOpen
    val Format: ImageVector = Icons.Rounded.VideoFile
    val Network: ImageVector = Icons.Rounded.SignalCellularAlt
    val Browser: ImageVector = Icons.Rounded.Public
    val CustomCommand: ImageVector = Icons.Rounded.Terminal
    val Appearance: ImageVector = Icons.Rounded.Palette
    val Interface: ImageVector = Icons.Rounded.ViewQuilt
    val About: ImageVector = Icons.Rounded.Info

    // Actions & Status
    val Check: ImageVector = Icons.Rounded.Check
    val CheckCircle: ImageVector = Icons.Rounded.CheckCircle
    val Close: ImageVector = Icons.Rounded.Close
    val ContentCopy: ImageVector = Icons.Rounded.ContentCopy
    val ContentPaste: ImageVector = Icons.Rounded.ContentPaste
    val Cookie: ImageVector = Icons.Rounded.Cookie
    val DeleteOutline: ImageVector = Icons.Rounded.DeleteOutline
    val Download: ImageVector = Icons.Rounded.Download
    val DownloadDone: ImageVector = Icons.Rounded.DownloadDone
    val ErrorOutline: ImageVector = Icons.Rounded.ErrorOutline
    val ExpandLess: ImageVector = Icons.Rounded.ExpandLess
    val ExpandMore: ImageVector = Icons.Rounded.ExpandMore
    val Inbox: ImageVector = Icons.Rounded.Inbox
    val Link: ImageVector = Icons.Rounded.Link
    val OpenInNew: ImageVector = Icons.AutoMirrored.Rounded.OpenInNew
    val Refresh: ImageVector = Icons.Rounded.Refresh
    val Search: ImageVector = Icons.Rounded.Search
    val Send: ImageVector = Icons.AutoMirrored.Rounded.Send
    val Share: ImageVector = Icons.Rounded.Share
    val Tune: ImageVector = Icons.Rounded.Tune
    val UploadFile: ImageVector = Icons.Rounded.UploadFile
    val WarningAmber: ImageVector = Icons.Rounded.WarningAmber
    val PlayArrow: ImageVector = Icons.Rounded.PlayArrow
    val Pause: ImageVector = Icons.Rounded.Pause
    val VolumeUp: ImageVector = Icons.AutoMirrored.Rounded.VolumeUp
    val VolumeOff: ImageVector = Icons.AutoMirrored.Rounded.VolumeOff
    val CleaningServices: ImageVector = Icons.Rounded.CleaningServices
    val Shield: ImageVector = Icons.Rounded.Shield
    val DesktopWindows: ImageVector = Icons.Rounded.DesktopWindows
    val VerifiedUser: ImageVector = Icons.Rounded.VerifiedUser

    // File categories
    val FileApk: ImageVector = Icons.Rounded.Android
    val FileImage: ImageVector = Icons.Rounded.Image
    val FileGeneric: ImageVector = Icons.Rounded.InsertDriveFile
    val FileAudioTrack: ImageVector = Icons.Rounded.Audiotrack

    // Format presets
    val AutoAwesome: ImageVector = Icons.Rounded.AutoAwesome
    val Hd: ImageVector = Icons.Rounded.Hd
    val Sd: ImageVector = Icons.Rounded.Sd
    val AudioFile: ImageVector = Icons.Rounded.AudioFile
    val MusicNote: ImageVector = Icons.Rounded.MusicNote
    val VideoFile: ImageVector = Icons.Rounded.VideoFile
}
