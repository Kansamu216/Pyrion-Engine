package dev.kansamu.instances;

import com.simibubi.create.content.kinetics.base.RotatingInstance;

/** Uses the distribution's DTO and public setters. No game, level, visualization manager or fake API. */
public final class CreateProbe {
    public static void main(String[] args) throws Exception {
        var source = RotatingInstance.class.getProtectionDomain().getCodeSource();
        System.out.println("Create input " + new java.io.File(source.getLocation().getPath()).getName());
        // No Create registry is initialized offline. The real instance object accepts an unused type here.
        var bridge = new CreateRotors(null);
        var a = bridge.new Group();
        var b = bridge.new Group();
        var test = a.createInstance();
        test.setChanged();
        GpuProbe.require(bridge.drain()==1 && a.batch().size()==1, "coalesce");
        test.setVisible(false);
        bridge.drain();
        GpuProbe.require(a.batch().size()==0, "hide");
        test.setVisible(true);
        bridge.drain();
        b.stealInstance(test);
        bridge.drain();
        GpuProbe.require(a.batch().size()==0 && b.batch().size()==1, "single owner");
        test.delete();
        test.setVisible(true);
        bridge.drain();
        GpuProbe.require(b.batch().size()==0 && !test.handle().isVisible(), "delete");
        System.out.println("Flywheel Instancer: coalescing, hide/show, transfer and deletion passed");
        GpuProbe.run(new GpuProbe.Scene() {
            final RotatingInstance[] instances = new RotatingInstance[GpuProbe.SIDE*GpuProbe.SIDE];
            public RotorBatch batch() { return a.batch(); }
            public void sync() { bridge.drain(); }
            public void put(int i, int location) {
                if (instances[i] == null) instances[i] = a.createInstance();
                var instance = instances[i];
                instance.setPosition(location%GpuProbe.SIDE, location/GpuProbe.SIDE, 0f);
                instance.setRotationAxis(0f,0f,1f).setRotationalSpeed(90).setRotationOffset(0);
                instance.colorArgb(0xfff0973a);
                instance.setChanged();
            }
            public void remove(int i) { instances[i].delete(); instances[i]=null; }
        });
    }
}
