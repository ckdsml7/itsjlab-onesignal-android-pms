import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MyWebChromeClient(private val activity: AppCompatActivity) : WebChromeClient() {
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    // 파일 선택 다이얼로그 호출
    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
    ): Boolean {
        // 기존 콜백이 있으면 취소
        this.filePathCallback?.onReceiveValue(null)
        this.filePathCallback = filePathCallback

        // 파일 선택 인텐트 생성
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*" // 모든 파일 유형 허용 (필요 시 image/* 등으로 제한)
            if (fileChooserParams?.acceptTypes?.isNotEmpty() == true) {
                type = fileChooserParams.acceptTypes[0] // 웹 페이지에서 지정한 파일 유형 사용
            }
        }

        // ActivityResultLauncher로 파일 선택 결과 처리
        fileChooserLauncher.launch(intent)
        return true
    }

    // registerForActivityResult 정의
    private val fileChooserLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == AppCompatActivity.RESULT_OK) {
            val data: Intent? = result.data
            // 선택된 파일 URI 처리
            val results: Array<Uri>? = data?.data?.let { uri -> arrayOf(uri) }
            filePathCallback?.onReceiveValue(results ?: WebChromeClient.FileChooserParams.parseResult(result.resultCode, data))
        } else {
            // 사용자가 파일 선택을 취소한 경우
            filePathCallback?.onReceiveValue(null)
        }
        filePathCallback = null
    }
}