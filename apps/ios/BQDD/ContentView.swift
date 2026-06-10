import SwiftUI

struct ContentView: View {
    var body: some View {
        TabView {
            DirectMeasurementView()
                .tabItem { Label("直接", systemImage: "ruler") }

            IndirectMeasurementView()
                .tabItem { Label("间接", systemImage: "function") }

            BatchMeasurementView()
                .tabItem { Label("批量", systemImage: "tablecells") }
        }
    }
}

#Preview {
    ContentView()
}
