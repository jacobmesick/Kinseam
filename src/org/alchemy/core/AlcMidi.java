/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Receiver;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;

/**
 * Shared MIDI input for Kinseam. Opens every MIDI controller once and passes
 * buttons (notes) and knobs/faders (CC) to listeners, so modules don't each grab
 * the device. A control is identified by an int "id": notes are 0-127, CCs are
 * 1000 + CC number. {@link #describe(int)} turns an id into text.
 */
public final class AlcMidi {

    /** Called on the MIDI thread - keep it quick (use SwingUtilities.invokeLater for UI work). */
    public interface Listener {

        /** @param id control id (note, or 1000+CC)  @param value 0..127 (note-off = 0) */
        void control(int id, int value);
    }

    public static final int CC = 1000;

    /** Kinseam: sees every message with where it came from (MIDI thread) - the MIDI monitor */
    public interface Monitor {

        void message(String device, int channel, int id, int value);
    }
    private final List<Monitor> monitors = new CopyOnWriteArrayList<Monitor>();
    /** Channel (1-16) and controller of the message being handled right now */
    private volatile int lastChannel = 0;
    private volatile String lastDevice = "";
    private final List<String> deviceNames = new CopyOnWriteArrayList<String>();
    private static final AlcMidi INSTANCE = new AlcMidi();

    public static AlcMidi get() {
        return INSTANCE;
    }

    private final List<MidiDevice> devices = new ArrayList<MidiDevice>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<Listener>();
    private final int[] values = new int[CC + 128];
    private volatile Listener learner;
    private String status = "Off";

    private AlcMidi() {
    }

    /** Open all MIDI inputs if not already open. */
    public synchronized void use() {
        if (Alchemy.HELPER) {
            return;   // one program at a time can have a controller
        }
        if (!devices.isEmpty()) {
            return;
        }
        for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
            try {
                MidiDevice d = MidiSystem.getMidiDevice(info);
                if (d.getMaxTransmitters() == 0 || d instanceof Sequencer || d instanceof Synthesizer) {
                    continue;
                }
                d.open();
                final String name = info.getName();
                d.getTransmitter().setReceiver(new Receiver() {

                    public void send(MidiMessage m, long t) {
                        receive(m, name);
                    }

                    public void close() {
                    }
                });
                devices.add(d);
                if (!deviceNames.contains(info.getName())) {
                    deviceNames.add(info.getName());
                }
            } catch (Exception ex) {
                // busy or unavailable
            }
        }
        status = devices.isEmpty() ? "No MIDI controllers found"
                : devices.get(0).getDeviceInfo().getName() + (devices.size() > 1 ? " +" + (devices.size() - 1) : "");
    }

    public synchronized void close() {
        for (MidiDevice d : devices) {
            try {
                d.close();
            } catch (Exception ex) {
            }
        }
        devices.clear();
        deviceNames.clear();
        status = "Off";
    }

    public String getStatus() {
        return status;
    }

    public void addMonitor(Monitor m) {
        monitors.add(m);
    }

    public void removeMonitor(Monitor m) {
        monitors.remove(m);
    }

    /** Names of the MIDI controllers that are open */
    public List<String> getDeviceNames() {
        return new ArrayList<String>(deviceNames);
    }

    /** Channel 1-16 of the message being handled (inside a listener), 0 if unknown */
    public int lastChannel() {
        return lastChannel;
    }

    /** Controller name of the message being handled (inside a listener) */
    public String lastDevice() {
        return lastDevice;
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** The next button press or knob move goes to this listener only (once), e.g. for MIDI learn. */
    public void learnNext(Listener l) {
        use();
        learner = l;
    }

    public void cancelLearn() {
        learner = null;
    }

    /** Last value of a control, 0..127 */
    public int getValue(int id) {
        return id >= 0 && id < values.length ? values[id] : 0;
    }

    public static String describe(int id) {
        if (id < 0) {
            return "none";
        }
        return id >= CC ? "CC " + (id - CC) : "note " + id;
    }

    private void receive(MidiMessage m, String device) {
        if (!(m instanceof ShortMessage)) {
            return;
        }
        ShortMessage s = (ShortMessage) m;
        lastChannel = s.getChannel() + 1;
        lastDevice = device;
        int id, value;
        switch (s.getCommand()) {
            case ShortMessage.NOTE_ON:
                id = s.getData1();
                value = s.getData2();
                break;
            case ShortMessage.NOTE_OFF:
                id = s.getData1();
                value = 0;
                break;
            case ShortMessage.CONTROL_CHANGE:
                id = CC + s.getData1();
                value = s.getData2();
                break;
            default:
                return;
        }
        values[id] = value;
        for (Monitor mo : monitors) {
            try {
                mo.message(device, s.getChannel() + 1, id, value);
            } catch (Exception ex) {
            }
        }
        Listener l = learner;
        if (l != null && value > 0) {
            learner = null;
            l.control(id, value);
            return;
        }
        for (Listener li : listeners) {
            try {
                li.control(id, value);
            } catch (Exception ex) {
            }
        }
    }
}
