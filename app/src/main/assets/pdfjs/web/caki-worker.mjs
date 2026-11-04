// Android WebView'da Web Worker istekleri her zaman uygulamaya yönlendirilmeyebiliyor.
// pdf.js çekirdeğini ana iş parçacığında çalıştırarak worker'a hiç bağımlı olmuyoruz
// (cmap/font/wasm istekleri de böylece ana sayfadan yapılır ve uygulamadan sunulur).
import * as pdfjsWorker from "../build/pdf.worker.mjs";
globalThis.pdfjsWorker = pdfjsWorker;
