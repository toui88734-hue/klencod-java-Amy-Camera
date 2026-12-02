import SwiftUI

struct CameraView: View {
    // متغيرات الحالة للتحكم في الواجهة
    @State private var selectedZoom: String = "1x"
    @State private var selectedMode: String = "PHOTO"
    @State private var isFlashOn: Bool = false
    
    let modes = ["CINEMATIC", "VIDEO", "PHOTO", "PORTRAIT", "PANO"]
    let zooms = [".5", "1x", "2", "3"]
    
    var body: some View {
        ZStack {
            // لون الخلفية الأسود العام
            Color.black.ignoresSafeArea()
            
            VStack(spacing: 0) {
                // 1. الشريط العلوي (Top Bar)
                topBar
                
                // 2. شاشة العرض (Viewfinder)
                // هنا يمكنك وضع الكاميرا الحقيقية لاحقاً
                Rectangle()
                    .fill(Color.white)
                    .ignoresSafeArea(edges: .horizontal)
                
                // 3. منطقة التحكم السفلية (Bottom Controls)
                bottomControls
            }
        }
        // إخفاء شريط الحالة العلوي للآيفون للحصول على مظهر كامل
        .statusBar(hidden: true)
    }
    
    // MARK: - 1. Top Bar
    private var topBar: some View {
        HStack {
            // زر الفلاش
            Button(action: { isFlashOn.toggle() }) {
                Image(systemName: isFlashOn ? "bolt.fill" : "bolt.slash.fill")
                    .foregroundColor(isFlashOn ? .yellow : .white)
                    .font(.system(size: 20))
            }
            
            Spacer()
            
            // زر السهم لأعلى
            Button(action: {}) {
                Image(systemName: "chevron.up")
                    .foregroundColor(.white)
                    .font(.system(size: 16, weight: .bold))
                    .padding(8)
                    .background(Color.black.opacity(0.3))
                    .clipShape(Circle())
            }
            
            Spacer()
            
            // زر اللايف فوتو
            Button(action: {}) {
                Image(systemName: "livephoto")
                    .foregroundColor(.white)
                    .font(.system(size: 20))
            }
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 16)
        .background(Color.gray.opacity(0.4)) // خلفية رمادية شفافة
    }
    
    // MARK: - 2. Bottom Controls
    private var bottomControls: some View {
        VStack(spacing: 20) {
            
            // صف الفلاتر والزوم
            HStack {
                // زر الفلتر (أصفر)
                Button(action: {}) {
                    Image(systemName: "camera.filters")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(.black)
                        .padding(10)
                        .background(Color.yellow)
                        .clipShape(Circle())
                }
                
                Spacer()
                
                // شريط الزوم (0.5x, 1x, 2, 3)
                HStack(spacing: 0) {
                    ForEach(zooms, id: \.self) { zoom in
                        Button(action: { selectedZoom = zoom }) {
                            Text(zoom)
                                .font(.system(size: 14, weight: .bold))
                                .foregroundColor(selectedZoom == zoom ? .black : .white)
                                .frame(width: 45, height: 35)
                                .background(selectedZoom == zoom ? Color.yellow : Color.clear)
                                .clipShape(Circle())
                        }
                    }
                }
                .padding(.horizontal, 5)
                .background(Color.gray.opacity(0.5))
                .clipShape(Capsule())
                
                Spacer()
                
                // مساحة فارغة لموازنة التصميم
                Color.clear.frame(width: 40)
            }
            .padding(.horizontal, 20)
            
            // صف اختيار الوضع (Modes)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 25) {
                    ForEach(modes, id: \.self) { mode in
                        Button(action: { selectedMode = mode }) {
                            Text(mode)
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(selectedMode == mode ? .yellow : .white.opacity(0.6))
                        }
                    }
                }
                .padding(.horizontal, 20)
                .frame(maxWidth: .infinity, alignment: .center)
            }
            
            // صف التصوير (زر الغالق وقلب الكاميرا)
            HStack {
                // مساحة فارغة لموازنة التصميم
                Color.clear.frame(width: 50)
                
                Spacer()
                
                // زر الغالق (Shutter Button)
                Button(action: {
                    // كود التقاط الصورة هنا
                }) {
                    ZStack {
                        Circle()
                            .stroke(Color.white, lineWidth: 4)
                            .frame(width: 70, height: 70)
                        Circle()
                            .fill(Color.white)
                            .frame(width: 58, height: 58)
                    }
                }
                
                Spacer()
                
                // زر تدوير الكاميرا
                Button(action: {
                    // كود قلب الكاميرا هنا
                }) {
                    Image(systemName: "arrow.triangle.2.circlepath.camera")
                        .font(.system(size: 22, weight: .medium))
                        .foregroundColor(.white)
                        .padding(15)
                        .background(Color.black.opacity(0.5))
                        .clipShape(Circle())
                }
                .frame(width: 50) // لموازنة الحجم
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 30) // مسافة لشريط الآيفون السفلي
        }
        .padding(.top, 20)
        .background(Color.gray.opacity(0.4)) // خلفية رمادية شفافة
    }
}

// MARK: - Preview
struct CameraView_Previews: PreviewProvider {
    static var previews: some View {
        CameraView()
    }
}