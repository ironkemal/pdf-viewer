package android.print;

import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;

import java.io.File;

/**
 * Bir PrintDocumentAdapter'ın (ör. WebView) çıktısını yazdırma ekranı açmadan PDF dosyasına yazar.
 * LayoutResultCallback / WriteResultCallback kurucuları yalnızca bu paketten erişilebilir olduğundan
 * sınıf android.print paketindedir.
 */
public final class PdfExporter {
    public interface Callback {
        void onDone(boolean ok, String error);
    }

    private PdfExporter() {}

    public static void export(final PrintDocumentAdapter adapter, PrintAttributes attrs, final File out, final Callback cb) {
        try {
            adapter.onStart();
        } catch (Exception ignored) {
        }
        adapter.onLayout(null, attrs, null, new PrintDocumentAdapter.LayoutResultCallback() {
            @Override
            public void onLayoutFinished(PrintDocumentInfo info, boolean changed) {
                final ParcelFileDescriptor pfd;
                try {
                    pfd = ParcelFileDescriptor.open(out,
                            ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE | ParcelFileDescriptor.MODE_READ_WRITE);
                } catch (Exception e) {
                    finish(adapter, cb, false, e.getMessage());
                    return;
                }
                adapter.onWrite(new PageRange[]{PageRange.ALL_PAGES}, pfd, new CancellationSignal(),
                        new PrintDocumentAdapter.WriteResultCallback() {
                            @Override
                            public void onWriteFinished(PageRange[] pages) {
                                close(pfd);
                                finish(adapter, cb, true, null);
                            }

                            @Override
                            public void onWriteFailed(CharSequence error) {
                                close(pfd);
                                finish(adapter, cb, false, error == null ? "yazılamadı" : error.toString());
                            }

                            @Override
                            public void onWriteCancelled() {
                                close(pfd);
                                finish(adapter, cb, false, "iptal edildi");
                            }
                        });
            }

            @Override
            public void onLayoutFailed(CharSequence error) {
                finish(adapter, cb, false, error == null ? "sayfa düzeni hatası" : error.toString());
            }

            @Override
            public void onLayoutCancelled() {
                finish(adapter, cb, false, "iptal edildi");
            }
        }, null);
    }

    private static void close(ParcelFileDescriptor pfd) {
        try {
            pfd.close();
        } catch (Exception ignored) {
        }
    }

    private static void finish(PrintDocumentAdapter adapter, Callback cb, boolean ok, String error) {
        try {
            adapter.onFinish();
        } catch (Exception ignored) {
        }
        cb.onDone(ok, error);
    }
}
