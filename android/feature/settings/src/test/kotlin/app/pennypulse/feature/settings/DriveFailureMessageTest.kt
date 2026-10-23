package app.pennypulse.feature.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.backup.DriveHttpException
import app.pennypulse.core.backup.NeedsDriveConsentException
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import java.io.IOException
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Google's sign-in failures used to surface as "connection was cancelled"; each now names what to fix. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DriveFailureMessageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun msg(e: Throwable) = describeDriveFailure(context, e)

    @Test fun anUnregisteredAppSaysSo() {
        val unregistered = context.getString(R.string.drive_unregistered)
        assertEquals(unregistered, msg(ApiException(Status(CommonStatusCodes.INTERNAL_ERROR, "Unknown error [status=UNREGISTERED_ON_API_CONSOLE]"))))
        assertEquals(unregistered, msg(ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR))))
    }

    @Test fun missingConsentAsksToConnect() =
        assertEquals(context.getString(R.string.drive_needs_connect), msg(NeedsDriveConsentException(null)))

    @Test fun forbiddenPointsAtTheDriveApiAndTestUsers() =
        assertEquals(context.getString(R.string.drive_forbidden), msg(DriveHttpException(403, null)))

    @Test fun aNetworkFailureSaysOffline() = assertEquals(context.getString(R.string.drive_offline), msg(IOException("timeout")))
}
